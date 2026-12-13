-- Enable Firebase third-party authentication and grant Firebase users the
-- authenticated role before rollout. Review and remove legacy permissive policies.
-- These policies restrict writes. Existing public download URLs remain public.
begin;
drop policy if exists morgan_insert_media on storage.objects;
drop policy if exists morgan_delete_media on storage.objects;
drop policy if exists morgan_select_own_media on storage.objects;
create policy morgan_insert_media on storage.objects for insert to authenticated
with check (bucket_id = 'chat' and (storage.foldername(name))[1] = (auth.jwt()->>'sub'));
create policy morgan_select_own_media on storage.objects for select to authenticated
using (bucket_id = 'chat' and (storage.foldername(name))[1] = (auth.jwt()->>'sub'));
create policy morgan_delete_media on storage.objects for delete to authenticated
using (bucket_id = 'chat' and (storage.foldername(name))[1] = (auth.jwt()->>'sub'));
commit;
