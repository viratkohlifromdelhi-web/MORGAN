-- Migration: Smart Notifications Cron Logs + pg_cron / pg_net Scheduler
-- Project: Morgan OS (https://tjzgdzsasqrqukgmacho.supabase.co)
--
-- IMPORTANT:
-- Never hardcode real secrets in SQL migrations or git history.
-- Store both the Edge Function URL and a strong random cron secret in Supabase Vault
-- BEFORE running or relying on the scheduled job:
--
--   select vault.create_secret(
--     'https://tjzgdzsasqrqukgmacho.supabase.co/functions/v1/smart-notifications',
--     'smart_notif_function_url'
--   );
--
--   select vault.create_secret(
--     '<REPLACE_WITH_32+_CHAR_RANDOM_SECRET_MATCHING_SMART_NOTIF_CRON_SECRET>',
--     'smart_notif_cron_secret'
--   );
--
-- And set the exact same secret on the Edge Function runtime:
--   supabase secrets set SMART_NOTIF_CRON_SECRET='<SAME_RANDOM_SECRET>'
--   supabase secrets set GEMINI_API_KEY='<YOUR_GEMINI_API_KEY>'
--   supabase secrets set GEMINI_MODEL='gemini-3.5-flash-lite'

begin;

-- 1. Delivery & cron execution audit table
create table if not exists public.cron_notification_logs (
  id uuid primary key default gen_random_uuid(),
  ran_at timestamptz not null default now(),
  ran_at_ms bigint not null,
  mode text not null check (mode in ('AUTO_DISPATCH', 'PROCESS_SCHEDULES', 'SEND_NOW', 'AI_PREVIEW')),
  sent_count integer not null default 0 check (sent_count >= 0),
  skipped_count integer not null default 0 check (skipped_count >= 0),
  failed_count integer not null default 0 check (failed_count >= 0),
  ai_model_used text not null default '',
  sample_title text not null default '',
  sample_body text not null default '',
  status text not null default 'OK' check (status in ('OK', 'PARTIAL', 'SKIPPED', 'ERROR')),
  error text not null default '',
  metadata jsonb not null default '{}'::jsonb
);

create index if not exists idx_cron_notification_logs_ran_at
  on public.cron_notification_logs (ran_at desc);

create index if not exists idx_cron_notification_logs_mode_ran_at
  on public.cron_notification_logs (mode, ran_at desc);

-- 2. Strict RLS: service_role full access, Morgan Super Admin read-only, anon denied
alter table public.cron_notification_logs enable row level security;

revoke all on public.cron_notification_logs from anon;
revoke insert, update, delete, truncate on public.cron_notification_logs from authenticated;

drop policy if exists cron_logs_service_role_all on public.cron_notification_logs;
create policy cron_logs_service_role_all
  on public.cron_notification_logs
  for all
  to service_role
  using (true)
  with check (true);

drop policy if exists cron_logs_admin_select on public.cron_notification_logs;
create policy cron_logs_admin_select
  on public.cron_notification_logs
  for select
  to authenticated
  using ((auth.jwt() ->> 'sub') = 'jbycNE0K3rT07ZJvW8fksmkRyUz2');

-- 3. Enable pg_cron + pg_net safely (skip gracefully if extensions unavailable in local DB)
do $$
begin
  create extension if not exists pg_net with schema extensions;
exception
  when others then
    raise notice 'Skipping pg_net extension creation: %', sqlerrm;
end;
$$;

do $$
begin
  create extension if not exists pg_cron with schema pg_catalog;
exception
  when others then
    raise notice 'Skipping pg_cron extension creation: %', sqlerrm;
end;
$$;

-- 4. Helper invoked every 15 minutes (UTC) via pg_cron.
-- Reads endpoint URL & cron secret strictly from Supabase Vault at execution time.
create or replace function public.invoke_smart_notifications_cron()
returns void
language plpgsql
security definer
set search_path = public, vault, net, extensions
as $$
declare
  v_url text;
  v_secret text;
begin
  select decrypted_secret
    into v_url
    from vault.decrypted_secrets
   where name = 'smart_notif_function_url'
   limit 1;

  select decrypted_secret
    into v_secret
    from vault.decrypted_secrets
   where name = 'smart_notif_cron_secret'
   limit 1;

  if coalesce(v_url, '') = '' or coalesce(v_secret, '') = '' then
    raise notice 'smart-notifications cron skipped: vault secrets smart_notif_function_url / smart_notif_cron_secret not configured';
    return;
  end if;

  -- Run due admin-created schedules first
  perform net.http_post(
    url := v_url,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'X-Cron-Secret', v_secret
    ),
    body := jsonb_build_object('mode', 'PROCESS_SCHEDULES'),
    timeout_milliseconds := 25000
  );

  -- Evaluate per-user IST slots (morning 8:00 AM, nudge 4:30 PM, evening 8:30 PM)
  perform net.http_post(
    url := v_url,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'X-Cron-Secret', v_secret
    ),
    body := jsonb_build_object('mode', 'AUTO_DISPATCH'),
    timeout_milliseconds := 25000
  );
end;
$$;

revoke all on function public.invoke_smart_notifications_cron() from public;
revoke all on function public.invoke_smart_notifications_cron() from anon;
revoke all on function public.invoke_smart_notifications_cron() from authenticated;

-- 5. Idempotently register the 15-minute UTC pg_cron schedule
do $$
declare
  v_job_id bigint;
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    for v_job_id in
      select jobid from cron.job where jobname = 'morgan-smart-notifications-15m'
    loop
      perform cron.unschedule(v_job_id);
    end loop;

    perform cron.schedule(
      'morgan-smart-notifications-15m',
      '*/15 * * * *',
      $cron$select public.invoke_smart_notifications_cron();$cron$
    );
  else
    raise notice 'pg_cron extension not installed; skipping cron.schedule registration.';
  end if;
exception
  when others then
    raise notice 'Unable to register morgan-smart-notifications-15m cron job: %', sqlerrm;
end;
$$;

commit;
