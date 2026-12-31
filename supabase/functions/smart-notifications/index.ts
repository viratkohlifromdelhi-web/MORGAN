// Supabase Edge Function: smart-notifications
// Powers Morgan OS AI-driven morning greetings, seasonal/holiday wishes,
// inactivity/stats nudges, admin broadcasts, AI preview variations, and cron schedules.
//
// Security invariants:
// - Reads GEMINI_API_KEY strictly from Deno.env.get("GEMINI_API_KEY") (never hardcoded).
// - Verifies Firebase ID token (MORGAN_ADMIN_UID) for SEND_NOW & AI_PREVIEW.
// - Verifies SMART_NOTIF_CRON_SECRET (constant-time) OR MORGAN_ADMIN_UID for
//   AUTO_DISPATCH & PROCESS_SCHEDULES.
// - Never logs API keys, cron secrets, bearer tokens, or locked chat content.
// - Reuses send-push FCM HTTP v1 auth + strictly string data-only payload +
//   android.priority = "HIGH" and ttl = "60s" so Android renders inline immediately.

import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.10.0";

const FIREBASE_JWKS = createRemoteJWKSet(
  new URL(
    "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com",
  ),
);

const DEFAULT_PROJECT_ID = "gen-lang-client-0754090753";
const DEFAULT_FIRESTORE_DATABASE_ID =
  "ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81";
const DEFAULT_ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2";
const DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite";
const FALLBACK_GEMINI_MODEL = "gemini-4-hydrogen";
const FIRESTORE_API = "https://firestore.googleapis.com/v1/projects/";

const IST_OFFSET_MIN = 330; // UTC+5:30
const MS_PER_MIN = 60_000;
const MS_PER_HOUR = 3_600_000;
const MS_PER_DAY = 86_400_000;
const MAX_RECENT_HASHES = 20;
const MAX_FCM_BATCH = 100;
const MAX_USERS_SCAN = 10_000;
const MAX_TOKENS_CAP = 50_000;
const GEMINI_TIMEOUT_MS = 8_500;
const AUTO_SLOT_WINDOW_MIN = 44; // Safe window for 15-min pg_cron schedule without missing a tick.

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type, x-firebase-token, x-cron-secret",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const VALID_BADGE_ICONS = [
  "SUN",
  "JOKE",
  "PARTY",
  "TROPHY",
  "CHAT",
  "DICE",
  "SNOW",
  "FIREWORK",
  "ICE_CREAM",
] as const;
type BadgeIcon = (typeof VALID_BADGE_ICONS)[number];

type SmartCategory =
  | "MORGAN_MORNING"
  | "MORGAN_FUN"
  | "MORGAN_STATS"
  | "MORGAN_ADMIN";

const VALID_DEEP_LINKS = [
  "open_app",
  "play_ludo",
  "play_ttt",
  "play_chess",
  "open_chats",
  "view_history",
] as const;
type DeepLink = (typeof VALID_DEEP_LINKS)[number];

type AudienceType =
  | "ALL"
  | "SPECIFIC_USERS"
  | "INACTIVE_CHAT"
  | "INACTIVE_GAME"
  | "ACTIVE_PLAYERS";

type SmartMode =
  | "AI_PREVIEW"
  | "SEND_NOW"
  | "AUTO_DISPATCH"
  | "PROCESS_SCHEDULES";

type AutoSlotKey = "MORNING" | "NUDGE" | "EVENING";

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

interface NotificationVariation {
  title: string;
  body: string;
  subtext: string;
  badgeIcon: BadgeIcon;
  ctaLabel: string;
  deepLink: DeepLink;
}

interface UserNotificationRecord {
  uid: string;
  displayName: string;
  firstName: string;
  fullName: string;
  timezoneOffsetMin: number;
  lastChatSentAtMs: number;
  lastGamePlayedAtMs: number;
  lastAppOpenAtMs: number;
  gamesPlayedTotal: number;
  gamesWonTotal: number;
  gamesPlayed7d: number;
  gamesWon7d: number;
  favoriteGame: string;
  enableMorningGreeting: boolean;
  enableFunAndSeasonal: boolean;
  enableActivityNudges: boolean;
  quietHoursEnabled: boolean;
  quietHoursStartHour: number;
  quietHoursStartMinute: number;
  quietHoursEndHour: number;
  dailyAutoCount: number;
  dailyAutoDateIst: string;
  lastMorningDateIst: string;
  lastNudgeDateIst: string;
  lastEveningDateIst: string;
  recentNotificationHashes: string[];
  recentNotificationTitles: string[];
  tokens: string[];
}

interface AutopilotConfig {
  dailyAutoCap: number;
  morningEnabled: boolean;
  morningHourIst: number;
  morningMinuteIst: number;
  nudgeEnabled: boolean;
  nudgeHourIst: number;
  nudgeMinuteIst: number;
  inactivityThresholdDays: number;
  eveningEnabled: boolean;
  eveningHourIst: number;
  eveningMinuteIst: number;
  geminiModel: string;
  lastHeartbeatAtMs: number;
}

interface NotificationScheduleDoc {
  id: string;
  title: string;
  body: string;
  subtext: string;
  frequency: string;
  intervalValue: number;
  everyNHours?: number;
  everyNDays?: number;
  daysOfWeek: number[];
  istHour: number;
  istMinute: number;
  oneTimeDateIst: string;
  audience: AudienceType;
  targetUids: string[];
  badgeIcon: BadgeIcon;
  cta: string;
  ctaLabel: string;
  deepLink: DeepLink;
  aiDynamicRewrite: boolean;
  aiMood: string;
  customInstruction: string;
  allowDuringQuietHours: boolean;
  priorityOverride: boolean;
  status: string;
  nextRunAtMs: number;
  lastSentAtMs: number;
  lastSentCount: number;
  totalSentRuns: number;
}

interface SmartRequestBody {
  mode?: string;
  title?: string;
  body?: string;
  subtext?: string;
  badgeIcon?: string;
  ctaLabel?: string;
  deepLink?: string;
  cta?: string;
  category?: string;
  audience?: string;
  targetUids?: string[];
  aiMood?: string;
  customInstruction?: string;
  priorityOverride?: boolean;
  allowDuringQuietHours?: boolean;
  useAiRewrite?: boolean;
  scheduleId?: string;
  inactivityThresholdDays?: number;
}

interface LocalClockContext {
  year: number;
  month: number; // 1..12
  day: number; // 1..31
  hour: number; // 0..23
  minute: number; // 0..59
  minutesOfDay: number;
  dayOfWeekIso: number; // 1=Mon..7=Sun
  dayName: string;
  dateStr: string; // yyyy-MM-dd
  season: string;
  holiday: string | null;
  upcomingHoliday: string | null;
  isWeekend: boolean;
  isNewYearWindow: boolean;
}

type FsRawValue = {
  stringValue?: string;
  integerValue?: string;
  doubleValue?: number;
  booleanValue?: boolean;
  timestampValue?: string;
  nullValue?: null;
  arrayValue?: { values?: FsRawValue[] };
  mapValue?: { fields?: Record<string, FsRawValue> };
};
type FsRawFields = Record<string, FsRawValue>;

const rateBuckets = new Map<string, number[]>();
let cachedAccessToken: { token: string; expiresAtMs: number } | null = null;

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
  });
}

function validId(id: unknown): id is string {
  return typeof id === "string" && /^[A-Za-z0-9_-]{1,256}$/.test(id);
}

function clampInt(val: unknown, min: number, max: number, fallback: number): number {
  const num = Number(val);
  if (!Number.isFinite(num)) return fallback;
  return Math.min(max, Math.max(min, Math.trunc(num)));
}

function toNonNegInt(val: unknown, fallback = 0): number {
  const num = Number(val);
  if (!Number.isFinite(num) || num < 0) return fallback;
  return Math.trunc(num);
}

function toEpochMs(val: unknown): number {
  if (typeof val === "number" && Number.isFinite(val) && val > 0) {
    return val < 10_000_000_000 ? Math.trunc(val * 1000) : Math.trunc(val);
  }
  if (typeof val === "string" && val.trim().length > 0) {
    const trimmed = val.trim();
    if (/^\d+$/.test(trimmed)) {
      const parsedNum = Number(trimmed);
      if (Number.isFinite(parsedNum) && parsedNum > 0) {
        return parsedNum < 10_000_000_000
          ? Math.trunc(parsedNum * 1000)
          : Math.trunc(parsedNum);
      }
    }
    const parsedDate = Date.parse(trimmed);
    if (Number.isFinite(parsedDate) && parsedDate > 0) {
      return Math.trunc(parsedDate);
    }
  }
  return 0;
}

function checkRateLimit(key: string, maxRequests: number, windowMs = 60_000): boolean {
  const now = Date.now();
  const prev = rateBuckets.get(key) ?? [];
  const recent = prev.filter((ts) => now - ts < windowMs);
  if (recent.length >= maxRequests) {
    rateBuckets.set(key, recent);
    return false;
  }
  recent.push(now);
  rateBuckets.set(key, recent);
  if (rateBuckets.size > 2_000) {
    for (const [k, list] of rateBuckets) {
      if (!list.length || now - list[list.length - 1] >= windowMs) {
        rateBuckets.delete(k);
      }
    }
  }
  return true;
}

function timingSafeEqualStr(a: string, b: string): boolean {
  const enc = new TextEncoder();
  const ba = enc.encode(a);
  const bb = enc.encode(b);
  const maxLen = Math.max(ba.length, bb.length);
  let diff = ba.length ^ bb.length;
  for (let i = 0; i < maxLen; i++) {
    diff |= (ba[i] ?? 0) ^ (bb[i] ?? 0);
  }
  return diff === 0;
}

function extractBearer(req: Request): string {
  const auth = req.headers.get("authorization") ?? "";
  const match = /^Bearer\s+(.+)$/i.exec(auth.trim());
  return match ? match[1].trim() : "";
}

function adminUid(): string {
  return (Deno.env.get("FIREBASE_SUPER_ADMIN_UID") ?? DEFAULT_ADMIN_UID).trim();
}

function firestoreDatabaseId(): string {
  return (
    Deno.env.get("FIRESTORE_DATABASE_ID") ?? DEFAULT_FIRESTORE_DATABASE_ID
  ).trim();
}

// ---------------------------------------------------------------------------
// Google Service Account OAuth2 (reused from send-push/index.ts)
// ---------------------------------------------------------------------------

function base64UrlEncode(input: Uint8Array | string): string {
  const bytes =
    typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const cleaned = pem
    .replace(/\\n/g, "\n")
    .replace("-----BEGIN PRIVATE KEY-----", "")
    .replace("-----END PRIVATE KEY-----", "")
    .replace(/\s+/g, "");
  const binary = atob(cleaned);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function loadServiceAccount(): ServiceAccount {
  const rawJson = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ??
    Deno.env.get("FIREBASE_SERVICE_ACCOUNT") ??
    "";
  if (rawJson.trim()) {
    const parsed = JSON.parse(rawJson);
    if (parsed.project_id && parsed.client_email && parsed.private_key) {
      return {
        project_id: String(parsed.project_id),
        client_email: String(parsed.client_email),
        private_key: String(parsed.private_key),
      };
    }
  }

  const projectId = Deno.env.get("FIREBASE_PROJECT_ID") ?? DEFAULT_PROJECT_ID;
  const clientEmail = Deno.env.get("FIREBASE_CLIENT_EMAIL") ?? "";
  const privateKey = Deno.env.get("FIREBASE_PRIVATE_KEY") ?? "";
  if (!clientEmail || !privateKey) {
    throw new Error("Missing Firebase service account configuration.");
  }
  return {
    project_id: projectId,
    client_email: clientEmail,
    private_key: privateKey,
  };
}

async function getGoogleAccessToken(sa: ServiceAccount): Promise<string> {
  const nowMs = Date.now();
  if (cachedAccessToken && cachedAccessToken.expiresAtMs - 60_000 > nowMs) {
    return cachedAccessToken.token;
  }

  const iat = Math.floor(nowMs / 1000);
  const exp = iat + 3600;
  const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimSet = base64UrlEncode(
    JSON.stringify({
      iss: sa.client_email,
      scope:
        "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
      aud: "https://oauth2.googleapis.com/token",
      iat,
      exp,
    }),
  );

  const signingInput = `${header}.${claimSet}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(signingInput),
  );
  const jwt = `${signingInput}.${base64UrlEncode(new Uint8Array(signature))}`;

  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!tokenResp.ok) {
    throw new Error(`OAuth2 token exchange failed (${tokenResp.status})`);
  }
  const tokenJson = await tokenResp.json();
  const accessToken = String(tokenJson.access_token ?? "");
  const expiresInSec = Number(tokenJson.expires_in ?? 3600);
  cachedAccessToken = {
    token: accessToken,
    expiresAtMs: nowMs + expiresInSec * 1000,
  };
  return accessToken;
}

// ---------------------------------------------------------------------------
// Auth verification
// ---------------------------------------------------------------------------

async function verifyFirebaseToken(
  token: string,
  projectId: string,
): Promise<string | null> {
  if (!token || token.split(".").length !== 3) return null;
  const verified = await jwtVerify(token, FIREBASE_JWKS, {
    algorithms: ["RS256"],
    audience: projectId,
    issuer: `https://securetoken.google.com/${projectId}`,
    requiredClaims: ["sub", "exp", "iat"],
  }).catch(() => null);
  const uid = verified?.payload?.sub;
  return validId(uid) ? uid : null;
}

async function verifyAdminCaller(
  req: Request,
  projectId: string,
): Promise<{ status: 200 | 401 | 403; uid?: string }> {
  const xFirebaseToken = (req.headers.get("x-firebase-token") ?? "").trim();
  const bearerToken = extractBearer(req);
  const candidate = xFirebaseToken || bearerToken;
  if (!candidate) return { status: 401 };

  const uid = await verifyFirebaseToken(candidate, projectId);
  if (!uid) return { status: 401 };
  if (uid !== adminUid()) return { status: 403 };
  return { status: 200, uid };
}

async function verifyCronOrAdminCaller(
  req: Request,
  projectId: string,
): Promise<{ ok: boolean; status: 200 | 401 | 403; caller: "CRON" | "ADMIN" | null; uid?: string }> {
  const configuredSecret = (Deno.env.get("SMART_NOTIF_CRON_SECRET") ?? "").trim();
  const xCronSecret = (req.headers.get("x-cron-secret") ?? "").trim();
  const bearerToken = extractBearer(req);

  if (configuredSecret.length > 0) {
    if (xCronSecret && timingSafeEqualStr(xCronSecret, configuredSecret)) {
      return { ok: true, status: 200, caller: "CRON" };
    }
    if (bearerToken && timingSafeEqualStr(bearerToken, configuredSecret)) {
      return { ok: true, status: 200, caller: "CRON" };
    }
  }

  const adminCheck = await verifyAdminCaller(req, projectId);
  if (adminCheck.status === 200) {
    return { ok: true, status: 200, caller: "ADMIN", uid: adminCheck.uid };
  }
  return {
    ok: false,
    status: adminCheck.status === 403 ? 403 : 401,
    caller: null,
  };
}

// ---------------------------------------------------------------------------
// Firestore REST helpers (named DB)
// ---------------------------------------------------------------------------

function firestoreBaseUrl(projectId: string): string {
  return `${FIRESTORE_API}${projectId}/databases/${encodeURIComponent(firestoreDatabaseId())}/documents`;
}

function fsDecodeValue(val?: FsRawValue): unknown {
  if (!val) return undefined;
  if ("stringValue" in val) return val.stringValue ?? "";
  if ("integerValue" in val) return Number(val.integerValue ?? 0);
  if ("doubleValue" in val) return Number(val.doubleValue ?? 0);
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("timestampValue" in val) return val.timestampValue ?? "";
  if ("nullValue" in val) return null;
  if ("arrayValue" in val) {
    return (val.arrayValue?.values ?? []).map((item) => fsDecodeValue(item));
  }
  if ("mapValue" in val) {
    return fsDecodeFields(val.mapValue?.fields);
  }
  return undefined;
}

function fsDecodeFields(fields?: FsRawFields): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  if (!fields) return out;
  for (const [k, v] of Object.entries(fields)) {
    out[k] = fsDecodeValue(v);
  }
  return out;
}

function fsEncodeValue(val: unknown): FsRawValue {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    if (!Number.isFinite(val)) return { integerValue: "0" };
    return Number.isInteger(val)
      ? { integerValue: String(val) }
      : { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (val instanceof Date) return { timestampValue: val.toISOString() };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((item) => fsEncodeValue(item)) } };
  }
  if (typeof val === "object") {
    return {
      mapValue: { fields: fsEncodeFields(val as Record<string, unknown>) },
    };
  }
  return { stringValue: String(val) };
}

function fsEncodeFields(obj: Record<string, unknown>): FsRawFields {
  const out: FsRawFields = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v !== undefined) {
      out[k] = fsEncodeValue(v);
    }
  }
  return out;
}

function setNestedPath(
  target: Record<string, unknown>,
  path: string,
  value: unknown,
): void {
  const parts = path.split(".");
  let cursor: Record<string, unknown> = target;
  for (let i = 0; i < parts.length - 1; i++) {
    const key = parts[i];
    if (!cursor[key] || typeof cursor[key] !== "object" || Array.isArray(cursor[key])) {
      cursor[key] = {};
    }
    cursor = cursor[key] as Record<string, unknown>;
  }
  cursor[parts[parts.length - 1]] = value;
}

async function firestoreGetDoc(
  sa: ServiceAccount,
  accessToken: string,
  path: string,
): Promise<{ id: string; data: Record<string, unknown> } | null> {
  const resp = await fetch(`${firestoreBaseUrl(sa.project_id)}/${path}`, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  if (resp.status === 404) {
    await resp.body?.cancel();
    return null;
  }
  if (!resp.ok) {
    await resp.body?.cancel();
    throw new Error(`Firestore GET failed (${resp.status}) for ${path}`);
  }
  const json = await resp.json();
  const docName = String(json.name ?? path);
  return {
    id: docName.split("/").pop() ?? "",
    data: fsDecodeFields(json.fields),
  };
}

async function firestoreSetDoc(
  sa: ServiceAccount,
  accessToken: string,
  path: string,
  obj: Record<string, unknown>,
): Promise<void> {
  const resp = await fetch(`${firestoreBaseUrl(sa.project_id)}/${path}`, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields: fsEncodeFields(obj) }),
  });
  if (!resp.ok) {
    await resp.body?.cancel();
    throw new Error(`Firestore SET failed (${resp.status}) for ${path}`);
  }
  await resp.body?.cancel();
}

async function firestorePatchPaths(
  sa: ServiceAccount,
  accessToken: string,
  path: string,
  updates: Record<string, unknown>,
): Promise<void> {
  const paths = Object.keys(updates);
  if (!paths.length) return;
  const nested: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(updates)) {
    setNestedPath(nested, k, v);
  }
  const maskQuery = paths
    .map((p) => `updateMask.fieldPaths=${encodeURIComponent(p)}`)
    .join("&");
  const resp = await fetch(
    `${firestoreBaseUrl(sa.project_id)}/${path}?${maskQuery}`,
    {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ fields: fsEncodeFields(nested) }),
    },
  );
  if (!resp.ok) {
    await resp.body?.cancel();
    throw new Error(`Firestore PATCH failed (${resp.status}) for ${path}`);
  }
  await resp.body?.cancel();
}

async function firestoreListCollection(
  sa: ServiceAccount,
  accessToken: string,
  collectionPath: string,
  maskFieldPaths: string[] = [],
  pageSize = 500,
  maxDocs = MAX_USERS_SCAN,
): Promise<{ id: string; data: Record<string, unknown> }[]> {
  const base = `${firestoreBaseUrl(sa.project_id)}/${collectionPath}`;
  const docs: { id: string; data: Record<string, unknown> }[] = [];
  let pageToken = "";

  do {
    const url = new URL(base);
    url.searchParams.set("pageSize", String(pageSize));
    for (const field of maskFieldPaths) {
      url.searchParams.append("mask.fieldPaths", field);
    }
    if (pageToken) {
      url.searchParams.set("pageToken", pageToken);
    }
    const resp = await fetch(url, {
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    if (!resp.ok) {
      await resp.body?.cancel();
      throw new Error(
        `Firestore LIST failed (${resp.status}) for ${collectionPath}`,
      );
    }
    const page = await resp.json();
    for (const doc of page.documents ?? []) {
      const name = String(doc.name ?? "");
      const id = name.split("/").pop() ?? "";
      if (id) {
        docs.push({ id, data: fsDecodeFields(doc.fields) });
      }
      if (docs.length >= maxDocs) return docs;
    }
    pageToken = String(page.nextPageToken ?? "");
  } while (pageToken);

  return docs;
}

async function firestoreRunQueryByEquality(
  sa: ServiceAccount,
  accessToken: string,
  collectionId: string,
  fieldPath: string,
  stringValue: string,
  limit = 50,
  selectFieldPaths: string[] = [],
): Promise<{ id: string; data: Record<string, unknown> }[]> {
  const url = `${firestoreBaseUrl(sa.project_id)}:runQuery`;
  const structuredQuery: Record<string, unknown> = {
    from: [{ collectionId }],
    where: {
      fieldFilter: {
        field: { fieldPath },
        op: "EQUAL",
        value: { stringValue },
      },
    },
    limit,
  };
  if (selectFieldPaths.length > 0) {
    structuredQuery.select = {
      fields: selectFieldPaths.map((fp) => ({ fieldPath: fp })),
    };
  }
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ structuredQuery }),
  });
  if (!resp.ok) {
    await resp.body?.cancel();
    throw new Error(
      `Firestore runQuery failed (${resp.status}) for ${collectionId}`,
    );
  }
  const rows = await resp.json();
  const docs: { id: string; data: Record<string, unknown> }[] = [];
  if (Array.isArray(rows)) {
    for (const row of rows) {
      const doc = row?.document;
      if (!doc?.name) continue;
      const id = String(doc.name).split("/").pop() ?? "";
      if (id) {
        docs.push({ id, data: fsDecodeFields(doc.fields) });
      }
    }
  }
  return docs;
}

async function pruneDeadTokens(
  sa: ServiceAccount,
  accessToken: string,
  deadTokens: string[],
  tokenOwners: Map<string, Set<string>>,
): Promise<number> {
  if (!deadTokens.length) return 0;
  const uniqueDead = [...new Set(deadTokens)].slice(0, 200);
  const byUser = new Map<string, string[]>();
  for (const token of uniqueDead) {
    const owners = tokenOwners.get(token);
    if (!owners) continue;
    for (const ownerUid of owners) {
      if (!validId(ownerUid)) continue;
      const list = byUser.get(ownerUid) ?? [];
      list.push(token);
      byUser.set(ownerUid, list);
    }
  }
  const dbId = firestoreDatabaseId();
  const commitUrl = `${FIRESTORE_API}${sa.project_id}/databases/${encodeURIComponent(dbId)}/documents:commit`;
  const docBase = `projects/${sa.project_id}/databases/${dbId}/documents/users/`;
  const writes: unknown[] = [];
  for (const [ownerUid, badTokens] of byUser) {
    writes.push({
      transform: {
        document: `${docBase}${ownerUid}`,
        fieldTransforms: [
          {
            fieldPath: "fcmTokens",
            removeAllFromArray: {
              values: badTokens.map((stringValue) => ({ stringValue })),
            },
          },
        ],
      },
    });
  }
  if (!writes.length) return 0;
  try {
    const resp = await fetch(commitUrl, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ writes }),
    });
    await resp.body?.cancel();
    return resp.ok ? uniqueDead.length : 0;
  } catch {
    return 0;
  }
}

// ---------------------------------------------------------------------------
// Date, IST clock, season, holiday & quiet-hour helpers
// ---------------------------------------------------------------------------

const DAY_NAMES = [
  "Monday",
  "Tuesday",
  "Wednesday",
  "Thursday",
  "Friday",
  "Saturday",
  "Sunday",
];

function pad2(n: number): string {
  return String(Math.trunc(n)).padStart(2, "0");
}

function getLocalClock(nowMs: number, offsetMin = IST_OFFSET_MIN): LocalClockContext {
  const shifted = new Date(nowMs + offsetMin * MS_PER_MIN);
  const year = shifted.getUTCFullYear();
  const month = shifted.getUTCMonth() + 1;
  const day = shifted.getUTCDate();
  const hour = shifted.getUTCHours();
  const minute = shifted.getUTCMinutes();
  const jsDay = shifted.getUTCDay(); // 0=Sun..6=Sat
  const dayOfWeekIso = jsDay === 0 ? 7 : jsDay; // 1=Mon..7=Sun
  const dayName = DAY_NAMES[dayOfWeekIso - 1];
  const dateStr = `${year}-${pad2(month)}-${pad2(day)}`;
  const season = month === 12 || month <= 2
    ? "Winter"
    : month <= 5
    ? "Summer"
    : month <= 9
    ? "Monsoon"
    : "Festive Autumn";

  const holidayInfo = detectHoliday(year, month, day, dayOfWeekIso);
  return {
    year,
    month,
    day,
    hour,
    minute,
    minutesOfDay: hour * 60 + minute,
    dayOfWeekIso,
    dayName,
    dateStr,
    season,
    holiday: holidayInfo.today,
    upcomingHoliday: holidayInfo.upcoming,
    isWeekend: dayOfWeekIso === 5 || dayOfWeekIso === 6 || dayOfWeekIso === 7,
    isNewYearWindow: (month === 12 && day === 31) || (month === 1 && day === 1),
  };
}

function isFirstSundayOfAugust(month: number, day: number, dayOfWeekIso: number): boolean {
  return month === 8 && dayOfWeekIso === 7 && day <= 7;
}

function detectHoliday(
  year: number,
  month: number,
  day: number,
  dayOfWeekIso: number,
): { today: string | null; upcoming: string | null } {
  const mmdd = `${pad2(month)}-${pad2(day)}`;
  const lunarByYear: Record<number, Record<string, string>> = {
    2026: { "03-04": "Holi", "11-08": "Diwali" },
    2027: { "03-22": "Holi", "10-29": "Diwali" },
    2028: { "03-11": "Holi", "10-17": "Diwali" },
  };
  const fixedToday: Record<string, string> = {
    "01-01": `Happy New Year ${year}`,
    "01-14": "Makar Sankranti / Pongal",
    "01-26": "Republic Day",
    "02-14": "Valentine's Day",
    "08-15": "Independence Day",
    "10-02": "Gandhi Jayanti",
    "12-24": "Christmas Eve",
    "12-25": "Christmas",
    "12-31": `New Year's Eve ${year}`,
  };

  let today = fixedToday[mmdd] ?? lunarByYear[year]?.[mmdd] ?? null;
  if (!today && isFirstSundayOfAugust(month, day, dayOfWeekIso)) {
    today = "Friendship Day";
  }

  let upcoming: string | null = null;
  if (month === 12 && day >= 26 && day <= 30) {
    upcoming = `New Year's Eve & Happy New Year ${year + 1}`;
  } else if (month === 12 && day === 31) {
    upcoming = `Happy New Year ${year + 1}`;
  } else if (month === 1 && day >= 20 && day <= 25) {
    upcoming = "Republic Day";
  } else if (month === 12 && day >= 18 && day <= 23) {
    upcoming = "Christmas";
  } else if (month === 8 && day >= 10 && day <= 14) {
    upcoming = "Independence Day";
  } else if (month === 1 && day >= 1 && day <= 13) {
    upcoming = "Makar Sankranti / Pongal";
  }
  return { today, upcoming };
}

function isInQuietHours(
  user: UserNotificationRecord,
  nowMs: number,
  allowDuringQuietHours: boolean,
): boolean {
  if (allowDuringQuietHours || !user.quietHoursEnabled) return false;
  const local = getLocalClock(nowMs, user.timezoneOffsetMin);
  const startMin = user.quietHoursStartHour * 60 + user.quietHoursStartMinute;
  const endMin = user.quietHoursEndHour * 60;
  if (startMin === endMin) return false;
  if (startMin < endMin) {
    return local.minutesOfDay >= startMin && local.minutesOfDay < endMin;
  }
  // Overnight wrap-around (e.g. 22:30 -> 07:00)
  return local.minutesOfDay >= startMin || local.minutesOfDay < endMin;
}

function parseOneTimeDateIst(dateStr: string): { year: number; month: number; day: number } | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateStr.trim());
  if (!m) return null;
  const year = Number(m[1]);
  const month = Number(m[2]);
  const day = Number(m[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  const check = new Date(Date.UTC(year, month - 1, day));
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() + 1 !== month ||
    check.getUTCDate() !== day
  ) {
    return null;
  }
  return { year, month, day };
}

function istWallToEpochMs(
  year: number,
  month: number,
  day: number,
  hour: number,
  minute: number,
): number {
  return Date.UTC(year, month - 1, day, hour, minute, 0, 0) - IST_OFFSET_MIN * MS_PER_MIN;
}

function computeNextRunAtMs(schedule: NotificationScheduleDoc, fromMs: number): number {
  const freq = schedule.frequency.toUpperCase();
  const hour = clampInt(schedule.istHour, 0, 23, 8);
  const minute = clampInt(schedule.istMinute, 0, 59, 0);
  const istNow = getLocalClock(fromMs, IST_OFFSET_MIN);

  if (freq === "ONE_TIME") {
    const parsed = parseOneTimeDateIst(schedule.oneTimeDateIst);
    if (!parsed) return 0;
    const candidate = istWallToEpochMs(parsed.year, parsed.month, parsed.day, hour, minute);
    return candidate > fromMs ? candidate : 0;
  }

  if (freq === "REPETITIVE_HOURS" || (freq === "REPETITIVE" && (schedule.everyNHours ?? 0) > 0)) {
    const stepHours = clampInt(schedule.everyNHours ?? schedule.intervalValue, 1, 720, 6);
    const stepMs = stepHours * MS_PER_HOUR;
    const base = schedule.nextRunAtMs > 0 ? schedule.nextRunAtMs : fromMs;
    let next = base + stepMs;
    if (next <= fromMs) {
      const jumps = Math.floor((fromMs - base) / stepMs) + 1;
      next = base + jumps * stepMs;
    }
    return next;
  }

  if (freq === "REPETITIVE_DAYS" || freq === "REPETITIVE") {
    const stepDays = clampInt(schedule.everyNDays ?? schedule.intervalValue, 1, 365, 2);
    // Walk forward by calendar days in IST so Dec 31 -> Jan 1 rolls cleanly.
    let candidate = istWallToEpochMs(istNow.year, istNow.month, istNow.day, hour, minute);
    if (candidate <= fromMs) {
      const baseDate = new Date(Date.UTC(istNow.year, istNow.month - 1, istNow.day + stepDays));
      candidate = istWallToEpochMs(
        baseDate.getUTCFullYear(),
        baseDate.getUTCMonth() + 1,
        baseDate.getUTCDate(),
        hour,
        minute,
      );
    }
    return candidate;
  }

  if (freq === "WEEKLY") {
    const allowedDays = new Set(
      schedule.daysOfWeek
        .map((d) => clampInt(d, 1, 7, 0))
        .filter((d) => d >= 1 && d <= 7),
    );
    if (allowedDays.size === 0) {
      allowedDays.add(6);
      allowedDays.add(7);
    }
    for (let offset = 0; offset <= 8; offset++) {
      const d = new Date(Date.UTC(istNow.year, istNow.month - 1, istNow.day + offset));
      const jsDay = d.getUTCDay();
      const isoDay = jsDay === 0 ? 7 : jsDay;
      if (!allowedDays.has(isoDay)) continue;
      const candidate = istWallToEpochMs(
        d.getUTCFullYear(),
        d.getUTCMonth() + 1,
        d.getUTCDate(),
        hour,
        minute,
      );
      if (candidate > fromMs) return candidate;
    }
  }

  // DAILY (and default fallback)
  let candidate = istWallToEpochMs(istNow.year, istNow.month, istNow.day, hour, minute);
  if (candidate <= fromMs) {
    const tomorrow = new Date(Date.UTC(istNow.year, istNow.month - 1, istNow.day + 1));
    candidate = istWallToEpochMs(
      tomorrow.getUTCFullYear(),
      tomorrow.getUTCMonth() + 1,
      tomorrow.getUTCDate(),
      hour,
      minute,
    );
  }
  return candidate;
}

// ---------------------------------------------------------------------------
// Formatting, normalization & template resolution
// ---------------------------------------------------------------------------

function normalizeGameName(raw: unknown): string {
  const s = String(raw ?? "").trim().toUpperCase().replace(/[^A-Z0-9]+/g, "_");
  if (s.includes("CHESS")) return "Chess";
  if (s.includes("TIC") || s === "TTT") return "Tic Tac Toe";
  if (s.includes("SNAKE")) return "Snakes & Ladders";
  if (s.includes("DOT")) return "Dots & Boxes";
  if (s.includes("STRIKE") || s.includes("PITCH") || s.includes("CRICKET")) {
    return "Strike Pitch";
  }
  if (s.includes("LUDO")) return "Ludo";
  return "Ludo";
}

function normalizeBadgeIcon(raw: unknown, fallback: BadgeIcon = "SUN"): BadgeIcon {
  const s = String(raw ?? "").trim().toUpperCase().replace(/[\s-]+/g, "_");
  if ((VALID_BADGE_ICONS as readonly string[]).includes(s)) return s as BadgeIcon;
  if (s.includes("FIRE")) return "FIREWORK";
  if (s.includes("ICE")) return "ICE_CREAM";
  if (s.includes("SNOW") || s.includes("WINTER")) return "SNOW";
  if (s.includes("TROPH") || s.includes("STAT") || s.includes("WIN")) return "TROPHY";
  if (s.includes("DICE") || s.includes("LUDO") || s.includes("GAME")) return "DICE";
  if (s.includes("CHAT") || s.includes("MSG")) return "CHAT";
  if (s.includes("PART") || s.includes("WEEK") || s.includes("NEW_YEAR")) return "PARTY";
  if (s.includes("JOKE") || s.includes("FUN")) return "JOKE";
  return fallback;
}

function normalizeDeepLink(raw: unknown, fallback: DeepLink = "open_app"): DeepLink {
  const s = String(raw ?? "").trim().toLowerCase().replace(/[\s-]+/g, "_");
  if ((VALID_DEEP_LINKS as readonly string[]).includes(s)) return s as DeepLink;
  if (s.includes("ludo")) return "play_ludo";
  if (s.includes("ttt") || s.includes("tic")) return "play_ttt";
  if (s.includes("chess")) return "play_chess";
  if (s.includes("chat")) return "open_chats";
  if (s.includes("hist") || s.includes("stat")) return "view_history";
  return fallback;
}

function defaultCtaLabelForLink(deepLink: DeepLink): string {
  switch (deepLink) {
    case "play_ludo":
      return "Play Ludo";
    case "play_ttt":
      return "Play Tic Tac Toe";
    case "play_chess":
      return "Play Chess";
    case "open_chats":
      return "Open Chats";
    case "view_history":
      return "View History";
    default:
      return "Open App";
  }
}

function normalizeAudience(raw: unknown, fallback: AudienceType = "ALL"): AudienceType {
  const s = String(raw ?? "").trim().toUpperCase();
  if (
    s === "ALL" ||
    s === "SPECIFIC_USERS" ||
    s === "INACTIVE_CHAT" ||
    s === "INACTIVE_GAME" ||
    s === "ACTIVE_PLAYERS"
  ) {
    return s;
  }
  return fallback;
}

function normalizeCategory(raw: unknown, fallback: SmartCategory = "MORGAN_FUN"): SmartCategory {
  const s = String(raw ?? "").trim().toUpperCase();
  if (s === "MORGAN_MORNING" || s === "MORNING") return "MORGAN_MORNING";
  if (s === "MORGAN_FUN" || s === "FUN_EVENTS" || s === "FUN") return "MORGAN_FUN";
  if (s === "MORGAN_STATS" || s === "ACTIVITY_STATS" || s === "STATS") {
    return "MORGAN_STATS";
  }
  if (s === "MORGAN_ADMIN" || s === "ADMIN_BROADCAST" || s === "ADMIN") {
    return "MORGAN_ADMIN";
  }
  return fallback;
}

function clampText(raw: unknown, maxLen: number): string {
  const cleaned = String(raw ?? "")
    .replace(/\r?\n/g, " ")
    .replace(/\s+/g, " ")
    .replace(/\b(null|undefined|NaN)\b/gi, "")
    .replace(/\s+/g, " ")
    .trim();
  if (cleaned.length <= maxLen) return cleaned;
  const sliced = cleaned.slice(0, maxLen);
  const lastSpace = sliced.lastIndexOf(" ");
  if (lastSpace > Math.floor(maxLen * 0.6)) {
    return sliced.slice(0, lastSpace).trimEnd().replace(/[,;:\-]+$/, "");
  }
  return sliced.trimEnd();
}

function daysSince(lastMs: number, nowMs: number): number | null {
  if (!lastMs || lastMs <= 0) return null;
  if (lastMs >= nowMs) return 0;
  return Math.floor((nowMs - lastMs) / MS_PER_DAY);
}

function formatDaysPhrase(days: number | null): string {
  if (days === null) return "a few days";
  if (days <= 0) return "less than a day";
  if (days === 1) return "1 day";
  return `${days} days`;
}

function formatDaysValue(days: number | null): string {
  if (days === null) return "a few";
  if (days <= 0) return "0";
  return String(days);
}

function resolveTemplate(
  text: string,
  user: UserNotificationRecord,
  nowMs: number,
  options?: { useWeeklyStats?: boolean },
): string {
  if (!text) return "";
  const useWeekly = options?.useWeeklyStats === true;
  const fullName = user.fullName?.trim() || user.firstName?.trim() || "Friend";
  const firstName = user.firstName?.trim() || fullName.split(/\s+/)[0] || "Friend";
  const gamesCount = useWeekly ? user.gamesPlayed7d : user.gamesPlayedTotal;
  const winsCount = useWeekly ? user.gamesWon7d : user.gamesWonTotal;
  const winRatePct = gamesCount > 0
    ? Math.min(100, Math.max(0, Math.round((winsCount * 100) / gamesCount)))
    : 0;
  const chatDays = daysSince(user.lastChatSentAtMs, nowMs);
  const gameDays = daysSince(user.lastGamePlayedAtMs, nowMs);
  const favGame = normalizeGameName(user.favoriteGame);

  let out = text;
  // Phrase-aware replacements first so "/chat_days days" never produces "0 days" or "1 days".
  out = out.replace(
    /(?<![A-Za-z0-9_/])\/chat_days\s+days\b|\{\{\s*days_since_chat\s*\}\}\s+days\b/gi,
    () => formatDaysPhrase(chatDays),
  );
  out = out.replace(
    /(?<![A-Za-z0-9_/])\/game_days\s+days\b|\{\{\s*days_since_game\s*\}\}\s+days\b/gi,
    () => formatDaysPhrase(gameDays),
  );

  // Longer tokens ordered before shorter prefixes (/first_name before /name, /games_7d before /games).
  const replacements: [RegExp, string][] = [
    [/(?<![A-Za-z0-9_/])\/first_name(?![A-Za-z0-9_])|\{\{\s*first_name\s*\}\}/gi, firstName],
    [/(?<![A-Za-z0-9_/])\/name(?![A-Za-z0-9_])|\{\{\s*name\s*\}\}/gi, fullName],
    [/(?<![A-Za-z0-9_/])\/games_7d(?![A-Za-z0-9_])|\{\{\s*games_7d\s*\}\}/gi, String(user.gamesPlayed7d)],
    [/(?<![A-Za-z0-9_/])\/games(?![A-Za-z0-9_])|\{\{\s*games_played\s*\}\}/gi, String(gamesCount)],
    [/(?<![A-Za-z0-9_/])\/wins_7d(?![A-Za-z0-9_])|\{\{\s*wins_7d\s*\}\}/gi, String(user.gamesWon7d)],
    [/(?<![A-Za-z0-9_/])\/wins(?![A-Za-z0-9_])|\{\{\s*wins\s*\}\}/gi, String(winsCount)],
    [/(?<![A-Za-z0-9_/])\/win_rate(?![A-Za-z0-9_])|\{\{\s*win_rate\s*\}\}/gi, `${winRatePct}%`],
    [/(?<![A-Za-z0-9_/])\/fav_game(?![A-Za-z0-9_])|\{\{\s*favorite_game\s*\}\}/gi, favGame],
    [/(?<![A-Za-z0-9_/])\/chat_days(?![A-Za-z0-9_])|\{\{\s*days_since_chat\s*\}\}/gi, formatDaysValue(chatDays)],
    [/(?<![A-Za-z0-9_/])\/game_days(?![A-Za-z0-9_])|\{\{\s*days_since_game\s*\}\}/gi, formatDaysValue(gameDays)],
  ];
  for (const [pattern, val] of replacements) {
    out = out.replace(pattern, () => val);
  }
  return out
    .replace(/\b0\s+days\b/gi, "less than a day")
    .replace(/\b1\s+days\b/gi, "1 day")
    .replace(/\b(null|undefined)\b/gi, "")
    .replace(/\s{2,}/g, " ")
    .trim();
}

function toSlashPreviewStyle(text: string): string {
  return text
    .replace(/\{\{\s*first_name\s*\}\}/gi, "/first_name")
    .replace(/\{\{\s*name\s*\}\}/gi, "/name")
    .replace(/\{\{\s*games_played\s*\}\}/gi, "/games")
    .replace(/\{\{\s*games_7d\s*\}\}/gi, "/games_7d")
    .replace(/\{\{\s*wins_7d\s*\}\}/gi, "/wins_7d")
    .replace(/\{\{\s*wins\s*\}\}/gi, "/wins")
    .replace(/\{\{\s*win_rate\s*\}\}/gi, "/win_rate")
    .replace(/\{\{\s*favorite_game\s*\}\}/gi, "/fav_game")
    .replace(/\{\{\s*days_since_chat\s*\}\}/gi, "/chat_days")
    .replace(/\{\{\s*days_since_game\s*\}\}/gi, "/game_days");
}

async function computeNotificationHash(title: string, body: string): Promise<string> {
  const normalized = `${title.trim().toLowerCase().replace(/\s+/g, " ")}|${body.trim().toLowerCase().replace(/\s+/g, " ")}`;
  const digest = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(normalized),
  );
  const bytes = new Uint8Array(digest);
  let hex = "";
  for (let i = 0; i < 8; i++) {
    hex += bytes[i].toString(16).padStart(2, "0");
  }
  return hex;
}

function appendRecentHash(existing: string[], nextHash: string): string[] {
  const deduped = existing.filter((h) => typeof h === "string" && h.length > 0 && h !== nextHash);
  deduped.push(nextHash);
  return deduped.slice(-MAX_RECENT_HASHES);
}

function appendRecentTitle(existing: string[], nextTitle: string): string[] {
  const clean = nextTitle.trim();
  if (!clean) return existing.slice(-10);
  const deduped = existing.filter((t) => typeof t === "string" && t.trim().length > 0 && t.toLowerCase() !== clean.toLowerCase());
  deduped.push(clean);
  return deduped.slice(-10);
}

// ---------------------------------------------------------------------------
// Curated local fallback bank (58 distinct, witty, non-repeating variations)
// ---------------------------------------------------------------------------

interface BankEntry extends NotificationVariation {
  tags: string[];
}

const FALLBACK_BANK: BankEntry[] = [
  // Good Morning (8)
  { tags: ["MORNING"], title: "Morning, {{first_name}}!", body: "Fresh day, clean slate, and zero bad rolls so far. Coffee first or Ludo first?", subtext: "MORGAN • GOOD MORNING", badgeIcon: "SUN", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["MORNING"], title: "Rise & shine, {{first_name}}", body: "Your squad is waking up slowly. Sneak in a morning check-in before the group chat explodes.", subtext: "MORGAN • GOOD MORNING", badgeIcon: "SUN", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["MORNING"], title: "Plot twist: you're up early", body: "Hey {{first_name}}, hope today treats you like a lucky streak of sixes without the triple-6 penalty.", subtext: "MORGAN • MORNING BOOST", badgeIcon: "SUN", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["MORNING"], title: "Good morning, {{first_name}}!", body: "Reminder: hydrate, stretch, and pretend you're totally ready for today's notifications.", subtext: "MORGAN • GOOD MORNING", badgeIcon: "SUN", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["MORNING"], title: "Sunrise check-in, {{first_name}}", body: "Today's forecast: 90% good vibes, 10% pretending to focus during morning calls.", subtext: "MORGAN • GOOD MORNING", badgeIcon: "SUN", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["MORNING"], title: "New day, new bragging rights", body: "{{first_name}}, one quick Tic Tac Toe round wakes up the brain faster than scrolling.", subtext: "MORGAN • MORNING SPARK", badgeIcon: "DICE", ctaLabel: "Play Tic Tac Toe", deepLink: "play_ttt" },
  { tags: ["MORNING"], title: "Chai, calm & chaos ready", body: "Morning {{first_name}}! Drop a quick hi before your friends claim you ghosted them.", subtext: "MORGAN • GOOD MORNING", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["MORNING"], title: "GM {{first_name}} — level up", body: "Start small today: win one message, one laugh, or one ruthless game of Chess.", subtext: "MORGAN • GOOD MORNING", badgeIcon: "SUN", ctaLabel: "Play Chess", deepLink: "play_chess" },

  // Winter / Ice Cream & Cozy Banter (6)
  { tags: ["WINTER", "FUN", "MORNING"], title: "Ice cream in winter?", body: "{{first_name}}, brave souls eat ice cream even when the blanket refuses to let go. Respect.", subtext: "MORGAN • WINTER BANTER", badgeIcon: "ICE_CREAM", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["WINTER", "FUN"], title: "Blanket burrito warning", body: "Leaving the cozy quilt counts as an extreme sport today, {{first_name}}. Warm up with a quick game?", subtext: "MORGAN • WINTER MOOD", badgeIcon: "SNOW", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["WINTER", "FUN"], title: "Chilly air, hot takes", body: "{{first_name}}, settles the debate with your squad: hot chai or reckless winter ice cream?", subtext: "MORGAN • WINTER DEBATE", badgeIcon: "ICE_CREAM", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["WINTER", "FUN"], title: "Cold hands, sharp mind", body: "Perfect weather to stay indoors and quietly dominate {{fav_game}}, {{first_name}}.", subtext: "MORGAN • WINTER ARC", badgeIcon: "SNOW", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["WINTER", "FUN"], title: "Zero chill outside today", body: "Good news {{first_name}}: Morgan runs warm even when your fingers regret leaving the pocket.", subtext: "MORGAN • WINTER JOKE", badgeIcon: "SNOW", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["WINTER", "FUN"], title: "Kulfi weather, honestly", body: "Scientists haven't proven it, {{first_name}}, but dessert tastes 2x better under a hoodie.", subtext: "MORGAN • WINTER VIBE", badgeIcon: "ICE_CREAM", ctaLabel: "Open App", deepLink: "open_app" },

  // New Year's Eve & Happy New Year 2027 (6)
  { tags: ["NEW_YEAR", "PARTY"], title: "Happy New Year 2027!", body: "{{first_name}}, wishing you loud laughs, loyal friends, and suspiciously lucky dice all year long.", subtext: "MORGAN • NEW YEAR 2027", badgeIcon: "FIREWORK", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["NEW_YEAR", "PARTY"], title: "2027 starts right now", body: "Cheers {{first_name}}! New year, upgraded energy, and zero mercy for anyone blocking your home stretch.", subtext: "MORGAN • NEW YEAR 2027", badgeIcon: "FIREWORK", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["NEW_YEAR", "PARTY"], title: "First flex of 2027", body: "Be the first in your circle to send a New Year message on Morgan, {{first_name}}.", subtext: "MORGAN • NEW YEAR 2027", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["NEW_YEAR", "NYE"], title: "Final hours of 2026!", body: "{{first_name}}, send your squad a last laugh of the year before the midnight fireworks hit.", subtext: "MORGAN • NYE COUNTDOWN", badgeIcon: "FIREWORK", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["NEW_YEAR", "NYE"], title: "One last rematch in 2026", body: "Don't carry an L into 2027, {{first_name}}. Squeeze in one decisive game tonight.", subtext: "MORGAN • NYE SHOWDOWN", badgeIcon: "FIREWORK", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["NEW_YEAR", "PARTY"], title: "Fresh chapter, {{first_name}}", body: "Resolution #1: text the friends who actually make you laugh. Resolution #2: win more games.", subtext: "MORGAN • HELLO 2027", badgeIcon: "PARTY", ctaLabel: "Open App", deepLink: "open_app" },

  // Republic Day (3)
  { tags: ["REPUBLIC_DAY", "HOLIDAY"], title: "Happy Republic Day!", body: "Proud vibes and bright skies today, {{first_name}}. Enjoy the holiday with your favorite crew.", subtext: "MORGAN • REPUBLIC DAY", badgeIcon: "PARTY", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["REPUBLIC_DAY", "HOLIDAY"], title: "Holiday mode unlocked", body: "{{first_name}}, extra free time on Republic Day means a full squad Ludo tournament is practically mandatory.", subtext: "MORGAN • HOLIDAY MATCH", badgeIcon: "DICE", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["REPUBLIC_DAY", "HOLIDAY"], title: "Saffron, white, green & chill", body: "Hope today feels celebratory and restful, {{first_name}}. Catch up with friends when you're free.", subtext: "MORGAN • REPUBLIC DAY", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },

  // Holi (3)
  { tags: ["HOLI", "HOLIDAY"], title: "Happy Holi, {{first_name}}!", body: "May your day be louder, brighter, and slightly messier than your group chat at midnight.", subtext: "MORGAN • FESTIVAL OF COLORS", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["HOLI", "HOLIDAY"], title: "Colors first, rematches later", body: "Safe, joyful Holi to you and your crew, {{first_name}}. Gujiya breaks pair great with Ludo.", subtext: "MORGAN • HAPPY HOLI", badgeIcon: "FIREWORK", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["HOLI", "HOLIDAY"], title: "Splash some chaos today", body: "{{first_name}}, send your squad a Holi wish before the phone goes into waterproof lock mode.", subtext: "MORGAN • HAPPY HOLI", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },

  // Diwali (3)
  { tags: ["DIWALI", "HOLIDAY"], title: "Happy Diwali, {{first_name}}!", body: "Wishing you bright nights, endless sweets, and unbeatable luck with every crew gathering.", subtext: "MORGAN • FESTIVAL OF LIGHTS", badgeIcon: "FIREWORK", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["DIWALI", "HOLIDAY"], title: "Lights on, game night on", body: "{{first_name}}, Diwali energy demands at least one legendary board-game comeback tonight.", subtext: "MORGAN • DIWALI NIGHT", badgeIcon: "FIREWORK", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["DIWALI", "HOLIDAY"], title: "Sparkles & sweet wins", body: "Light up the group chat with a festive wish, {{first_name}}. Happy Diwali from Morgan!", subtext: "MORGAN • HAPPY DIWALI", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },

  // Friendship Day (3)
  { tags: ["FRIENDSHIP_DAY", "HOLIDAY"], title: "Happy Friendship Day!", body: "{{first_name}}, ping the one friend who owes you food, a meme, or a Ludo rematch.", subtext: "MORGAN • FRIENDSHIP DAY", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["FRIENDSHIP_DAY", "HOLIDAY"], title: "Real ones deserve a text", body: "Send a quick shoutout to your favorite chaotic squad member today, {{first_name}}.", subtext: "MORGAN • BESTIES FIRST", badgeIcon: "PARTY", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["FRIENDSHIP_DAY", "HOLIDAY"], title: "Besties until someone rolls 6", body: "Celebrate Friendship Day by testing your bonds with a ruthless round of {{fav_game}}, {{first_name}}.", subtext: "MORGAN • FRIENDSHIP DAY", badgeIcon: "DICE", ctaLabel: "Play Ludo", deepLink: "play_ludo" },

  // Christmas (3)
  { tags: ["CHRISTMAS", "HOLIDAY"], title: "Merry Christmas, {{first_name}}!", body: "Warm cocoa, bright lights, and zero coal in your dice bag today. Enjoy the holiday!", subtext: "MORGAN • MERRY CHRISTMAS", badgeIcon: "SNOW", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["CHRISTMAS", "HOLIDAY"], title: "Santa approved this game", body: "{{first_name}}, wrap up the day with friends, laughter, and a cozy match on Morgan.", subtext: "MORGAN • HOLIDAY NIGHT", badgeIcon: "PARTY", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["CHRISTMAS", "HOLIDAY"], title: "Ho ho hold my turn", body: "Drop a festive note to your circle today, {{first_name}}. Wishes travel faster than reindeer.", subtext: "MORGAN • CHRISTMAS VIBE", badgeIcon: "SNOW", ctaLabel: "Open Chats", deepLink: "open_chats" },

  // Weekends Fri–Sun (6)
  { tags: ["WEEKEND", "FUN"], title: "Friday unlocked, {{first_name}}", body: "Alarm stress is officially paused. Time for unfiltered memes and late-night games.", subtext: "MORGAN • WEEKEND MODE", badgeIcon: "PARTY", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["WEEKEND", "FUN"], title: "Saturday party energy", body: "{{first_name}}, rally the crew for one chaotic Ludo room before plans magically disappear.", subtext: "MORGAN • WEEKEND PARTY", badgeIcon: "DICE", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["WEEKEND", "FUN"], title: "Sunday chill championship", body: "No rush today, {{first_name}}. Just lazy scrolling, snacks, and maybe one sly Chess win.", subtext: "MORGAN • SUNDAY RESET", badgeIcon: "PARTY", ctaLabel: "Play Chess", deepLink: "play_chess" },
  { tags: ["WEEKEND", "FUN"], title: "Weekend rule #1", body: "Ignore Monday until further notice, {{first_name}}. Your friends are definitely still awake.", subtext: "MORGAN • WEEKEND VIBE", badgeIcon: "JOKE", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["WEEKEND", "FUN"], title: "Who needs outside plans?", body: "Save your energy and pull a surprise victory in {{fav_game}} tonight, {{first_name}}.", subtext: "MORGAN • GAME NIGHT", badgeIcon: "DICE", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["WEEKEND", "FUN"], title: "Plot twist: you're free", body: "Quick {{first_name}}, challenge someone to a 2-minute Tic Tac Toe tiebreaker right now.", subtext: "MORGAN • WEEKEND SPARK", badgeIcon: "DICE", ctaLabel: "Play Tic Tac Toe", deepLink: "play_ttt" },

  // Chat Inactivity Nudges (4)
  { tags: ["INACTIVE_CHAT"], title: "Your chats miss you, {{first_name}}", body: "It's been {{days_since_chat}} days since your last message. One meme is all it takes to revive the room.", subtext: "MORGAN • SAY HI", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["INACTIVE_CHAT"], title: "Quiet room alert", body: "{{first_name}}, no messages in {{days_since_chat}} days? Your friends' inside jokes are falling behind.", subtext: "MORGAN • CATCH UP", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["INACTIVE_CHAT"], title: "Still on silent mode?", body: "Hey {{first_name}}, drop a quick check-in before someone starts a dramatic rumor you moved abroad.", subtext: "MORGAN • FRIEND CHECK", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },
  { tags: ["INACTIVE_CHAT"], title: "One-line comeback?", body: "A simple 'yo' after {{days_since_chat}} days hits harder than a whole essay, {{first_name}}.", subtext: "MORGAN • OPEN CHATS", badgeIcon: "CHAT", ctaLabel: "Open Chats", deepLink: "open_chats" },

  // Game Comeback Nudges (4)
  { tags: ["INACTIVE_GAME"], title: "Your dice are gathering dust", body: "{{first_name}}, {{days_since_game}} days without {{fav_game}}? Ready for a rust-shaking comeback match?", subtext: "MORGAN • COMEBACK TIME", badgeIcon: "DICE", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["INACTIVE_GAME"], title: "Unfinished business, {{first_name}}", body: "The board remembers you. Hop back into {{fav_game}} for one crisp win today.", subtext: "MORGAN • REMATCH CALL", badgeIcon: "DICE", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["INACTIVE_GAME"], title: "Board misses your strategy", body: "It's been {{days_since_game}} days off the table, {{first_name}}. Even one fast Tic Tac Toe counts.", subtext: "MORGAN • QUICK MATCH", badgeIcon: "DICE", ctaLabel: "Play Tic Tac Toe", deepLink: "play_ttt" },
  { tags: ["INACTIVE_GAME"], title: "Rust check: Chess edition", body: "{{first_name}}, your openings haven't forgotten you after {{days_since_game}} days. Time to test them?", subtext: "MORGAN • READY TO PLAY", badgeIcon: "TROPHY", ctaLabel: "Play Chess", deepLink: "play_chess" },

  // Active Player / Stats Flexes (4)
  { tags: ["STATS"], title: "{{games_7d}} games this week!", body: "Nice pace, {{first_name}} — {{wins_7d}} wins and counting in your recent streak. Check the scoreboard.", subtext: "MORGAN • YOUR STATS", badgeIcon: "TROPHY", ctaLabel: "View History", deepLink: "view_history" },
  { tags: ["STATS"], title: "Current flex: {{win_rate}}", body: "You're holding a {{win_rate}} win rate across {{games_played}} games, {{first_name}}. Keep it scary.", subtext: "MORGAN • LEADERBOARD", badgeIcon: "TROPHY", ctaLabel: "View History", deepLink: "view_history" },
  { tags: ["STATS"], title: "Crown check, {{first_name}}", body: "{{wins}} total wins in the vault and {{fav_game}} stays your signature move. Ready to pad the record?", subtext: "MORGAN • STATS FLEX", badgeIcon: "TROPHY", ctaLabel: "View History", deepLink: "view_history" },
  { tags: ["STATS"], title: "Hot streak watch", body: "{{first_name}} played {{games_7d}} matches over the last week. Think you can push the win rate higher?", subtext: "MORGAN • WEEKLY RECAP", badgeIcon: "TROPHY", ctaLabel: "View History", deepLink: "view_history" },

  // General Witty Jokes / Trivia / Challenges (5)
  { tags: ["FUN", "JOKE"], title: "Quick brain check", body: "{{first_name}}, why did the pawn break up with the rook? Zero diagonals in the relationship.", subtext: "MORGAN • DAILY JOKE", badgeIcon: "JOKE", ctaLabel: "Play Chess", deepLink: "play_chess" },
  { tags: ["FUN", "JOKE"], title: "Scientific Ludo fact", body: "Rolling a 1 when you need a 6 increases group-chat volume by 400%, {{first_name}}.", subtext: "MORGAN • FUN FACT", badgeIcon: "JOKE", ctaLabel: "Play Ludo", deepLink: "play_ludo" },
  { tags: ["FUN", "JOKE"], title: "Tiny daily dare", body: "{{first_name}}, challenge a friend right now without warning. Confidence wins half the match.", subtext: "MORGAN • DAILY DARE", badgeIcon: "DICE", ctaLabel: "Open App", deepLink: "open_app" },
  { tags: ["FUN", "JOKE"], title: "Unpopular opinion", body: "Winning Tic Tac Toe feels like solving quantum physics for 4 seconds straight, {{first_name}}.", subtext: "MORGAN • QUICK LAUGH", badgeIcon: "JOKE", ctaLabel: "Play Tic Tac Toe", deepLink: "play_ttt" },
  { tags: ["FUN", "JOKE"], title: "Snack break trivia", body: "{{first_name}}, what beats a late reply? Sending the funnier reply in the first place.", subtext: "MORGAN • GOOD VIBES", badgeIcon: "JOKE", ctaLabel: "Open Chats", deepLink: "open_chats" },
];

function selectFallbackVariations(
  mood: string,
  clock: LocalClockContext,
  count: number,
  excludeHashes: Set<string>,
  seedText = "",
): NotificationVariation[] {
  const m = mood.toUpperCase();
  const desiredTags: string[] = [];

  if (m.includes("NEW_YEAR") || m.includes("NYE") || clock.isNewYearWindow) {
    desiredTags.push("NEW_YEAR", "PARTY");
  } else if (clock.holiday?.includes("Republic Day") || m.includes("REPUBLIC")) {
    desiredTags.push("REPUBLIC_DAY", "HOLIDAY");
  } else if (clock.holiday?.includes("Holi") || m.includes("HOLI")) {
    desiredTags.push("HOLI", "HOLIDAY");
  } else if (clock.holiday?.includes("Diwali") || m.includes("DIWALI")) {
    desiredTags.push("DIWALI", "HOLIDAY");
  } else if (clock.holiday?.includes("Friendship") || m.includes("FRIENDSHIP")) {
    desiredTags.push("FRIENDSHIP_DAY", "HOLIDAY");
  } else if (clock.holiday?.includes("Christmas") || m.includes("CHRISTMAS")) {
    desiredTags.push("CHRISTMAS", "HOLIDAY");
  } else if (m.includes("MORNING")) {
    desiredTags.push("MORNING", ...(clock.season === "Winter" ? ["WINTER"] : []));
  } else if (m.includes("INACTIVE_CHAT") || m.includes("MISS")) {
    desiredTags.push("INACTIVE_CHAT");
  } else if (m.includes("INACTIVE_GAME") || m.includes("COMEBACK")) {
    desiredTags.push("INACTIVE_GAME");
  } else if (m.includes("STAT") || m.includes("FLEX")) {
    desiredTags.push("STATS");
  } else if (m.includes("WEEKEND") || m.includes("PARTY") || clock.isWeekend) {
    desiredTags.push("WEEKEND", "FUN");
  } else if (m.includes("WINTER") || m.includes("ICE") || clock.season === "Winter") {
    desiredTags.push("WINTER", "FUN", "JOKE");
  } else {
    desiredTags.push("FUN", "JOKE", "MORNING");
  }

  const prioritized = FALLBACK_BANK.filter((entry) =>
    entry.tags.some((t) => desiredTags.includes(t))
  );
  const rest = FALLBACK_BANK.filter((entry) => !prioritized.includes(entry));

  // Deterministic date+seed rotation so each day cycles cleanly through fresh options.
  let seed = 0;
  const seedInput = `${clock.dateStr}|${m}|${seedText}`;
  for (let i = 0; i < seedInput.length; i++) {
    seed = ((seed * 31) + seedInput.charCodeAt(i)) >>> 0;
  }

  const rotate = <T,>(arr: T[]): T[] => {
    if (arr.length <= 1) return arr;
    const copy = [...arr];
    for (let i = copy.length - 1; i > 0; i--) {
      seed = (seed * 1664525 + 1013904223) >>> 0;
      const j = seed % (i + 1);
      [copy[i], copy[j]] = [copy[j], copy[i]];
    }
    return copy;
  };

  const pool = [...rotate(prioritized), ...rotate(rest)];
  const out: NotificationVariation[] = [];
  for (const item of pool) {
    if (out.length >= count) break;
    // Quick pre-check hash only on raw text when excludeHashes has items.
    const quickKey = `${item.title.toLowerCase()}|${item.body.toLowerCase()}`;
    if (excludeHashes.has(quickKey)) continue;
    out.push({
      title: clampText(item.title, 48),
      body: clampText(item.body, 140),
      subtext: clampText(item.subtext.toUpperCase(), 36),
      badgeIcon: item.badgeIcon,
      ctaLabel: clampText(item.ctaLabel, 22),
      deepLink: item.deepLink,
    });
  }
  return out.length > 0 ? out : pool.slice(0, count).map((item) => ({
    title: item.title,
    body: item.body,
    subtext: item.subtext,
    badgeIcon: item.badgeIcon,
    ctaLabel: item.ctaLabel,
    deepLink: item.deepLink,
  }));
}

// ---------------------------------------------------------------------------
// Gemini REST generation (batch variations + automatic fallback model + bank)
// ---------------------------------------------------------------------------

interface GenerateCopyParams {
  mood: string;
  count: number;
  clock: LocalClockContext;
  customInstruction?: string;
  baseTitle?: string;
  baseBody?: string;
  userStatsSample?: string;
  avoidList?: string[];
  preferredModel?: string;
  defaultBadge?: BadgeIcon;
  defaultDeepLink?: DeepLink;
}

function sanitizeVariation(
  raw: Record<string, unknown>,
  defaultBadge: BadgeIcon,
  defaultDeepLink: DeepLink,
  defaultSubtext: string,
): NotificationVariation | null {
  const title = clampText(raw.title, 48);
  const body = clampText(raw.body, 140);
  if (!title || !body) return null;
  const badgeIcon = normalizeBadgeIcon(raw.badgeIcon, defaultBadge);
  const deepLink = normalizeDeepLink(raw.deepLink, defaultDeepLink);
  const rawCta = clampText(raw.ctaLabel, 22);
  const ctaLabel = rawCta || defaultCtaLabelForLink(deepLink);
  const rawSub = clampText(raw.subtext, 36).toUpperCase();
  const subtext = rawSub || defaultSubtext;
  return { title, body, subtext, badgeIcon, ctaLabel, deepLink };
}

function parseGeminiVariationsJson(
  text: string,
  defaultBadge: BadgeIcon,
  defaultDeepLink: DeepLink,
  defaultSubtext: string,
): NotificationVariation[] {
  const trimmed = text.trim()
    .replace(/^```(?:json)?\s*/i, "")
    .replace(/\s*```$/, "")
    .trim();
  if (!trimmed) return [];
  let parsed: unknown;
  try {
    parsed = JSON.parse(trimmed);
  } catch {
    return [];
  }

  const candidates: unknown[] = Array.isArray(parsed)
    ? parsed
    : parsed && typeof parsed === "object" && Array.isArray((parsed as Record<string, unknown>).variations)
    ? ((parsed as Record<string, unknown>).variations as unknown[])
    : parsed && typeof parsed === "object" && "title" in (parsed as Record<string, unknown>)
    ? [parsed]
    : [];

  const out: NotificationVariation[] = [];
  for (const item of candidates) {
    if (!item || typeof item !== "object") continue;
    const clean = sanitizeVariation(
      item as Record<string, unknown>,
      defaultBadge,
      defaultDeepLink,
      defaultSubtext,
    );
    if (clean) out.push(clean);
  }
  return out;
}

async function callGeminiModel(
  apiKey: string,
  model: string,
  prompt: string,
): Promise<string | null> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), GEMINI_TIMEOUT_MS);
  try {
    const endpoint =
      `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    const resp = await fetch(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify({
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: {
          responseMimeType: "application/json",
          temperature: 1.05,
          maxOutputTokens: 1400,
        },
      }),
      signal: controller.signal,
    });
    if (!resp.ok) {
      await resp.body?.cancel();
      return null;
    }
    const json = await resp.json();
    const parts = json?.candidates?.[0]?.content?.parts;
    if (!Array.isArray(parts)) return null;
    return parts
      .map((p: Record<string, unknown>) => (typeof p?.text === "string" ? p.text : ""))
      .join("")
      .trim() || null;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

async function generateFreshNotificationCopy(
  params: GenerateCopyParams,
): Promise<{ variations: NotificationVariation[]; modelUsed: string }> {
  const count = clampInt(params.count, 1, 10, 6);
  const defaultBadge = params.defaultBadge ?? (
    params.clock.isNewYearWindow ? "FIREWORK"
      : params.mood.toUpperCase().includes("MORNING") ? "SUN"
      : params.mood.toUpperCase().includes("STAT") ? "TROPHY"
      : params.mood.toUpperCase().includes("CHAT") ? "CHAT"
      : params.mood.toUpperCase().includes("GAME") ? "DICE"
      : params.clock.season === "Winter" ? "SNOW"
      : "JOKE"
  );
  const defaultDeepLink = params.defaultDeepLink ?? "open_app";
  const defaultSubtext = params.clock.isNewYearWindow
    ? `MORGAN • NEW YEAR ${params.clock.month === 12 ? params.clock.year + 1 : params.clock.year}`
    : params.mood.toUpperCase().includes("MORNING")
    ? "MORGAN • GOOD MORNING"
    : params.mood.toUpperCase().includes("STAT")
    ? "MORGAN • YOUR STATS"
    : "MORGAN • DAILY SPARK";

  const apiKey = (Deno.env.get("GEMINI_API_KEY") ?? "").trim();
  const primaryModel = (
    params.preferredModel?.trim() ||
    Deno.env.get("GEMINI_MODEL")?.trim() ||
    DEFAULT_GEMINI_MODEL
  );
  const modelsToTry = primaryModel === FALLBACK_GEMINI_MODEL
    ? [primaryModel]
    : [primaryModel, FALLBACK_GEMINI_MODEL];

  if (apiKey) {
    const avoidBlock = (params.avoidList ?? []).slice(-10).filter(Boolean).join("\n- ");
    const holidayLine = params.clock.holiday
      ? `Holiday today: ${params.clock.holiday}`
      : params.clock.upcomingHoliday
      ? `Upcoming holiday: ${params.clock.upcomingHoliday}`
      : "Holiday today: None";

    const prompt = [
      `You write crisp, witty, warm, modern mobile push notifications for Morgan OS (a minimal social chat & board-games app with Ludo, Chess, Tic Tac Toe, Snakes & Ladders, Dots & Boxes, and Strike Pitch).`,
      `Generate EXACTLY ${count} DISTINCT notification variations as JSON matching this exact schema:`,
      `{"variations":[{"title":"...","body":"...","subtext":"MORGAN • SHORT TAG","badgeIcon":"SUN|JOKE|PARTY|TROPHY|CHAT|DICE|SNOW|FIREWORK|ICE_CREAM","ctaLabel":"...","deepLink":"open_app|play_ludo|play_ttt|play_chess|open_chats|view_history"}]}`,
      ``,
      `Context:`,
      `- IST Date: ${params.clock.dateStr} (${params.clock.dayName})`,
      `- Time (IST): ${pad2(params.clock.hour)}:${pad2(params.clock.minute)}`,
      `- Season (India): ${params.clock.season}`,
      `- Weekend vibe: ${params.clock.isWeekend ? "Yes (Fri-Sun)" : "No"}`,
      `- ${holidayLine}`,
      `- Mood / Theme: ${params.mood}`,
      params.baseTitle ? `- Seed Title: ${params.baseTitle}` : "",
      params.baseBody ? `- Seed Body: ${params.baseBody}` : "",
      params.customInstruction ? `- Extra Instruction: ${params.customInstruction}` : "",
      params.userStatsSample ? `- Example user stats context: ${params.userStatsSample}` : "",
      ``,
      `Strict rules:`,
      `- Include template token {{first_name}} naturally in most variations (and optionally {{games_7d}}, {{wins_7d}}, {{win_rate}}, {{fav_game}}, {{days_since_chat}}, {{days_since_game}} when relevant to stats/nudges).`,
      `- title <= 48 chars, punchy & human, zero clickbait spam.`,
      `- body <= 140 chars, playful/clever/heartwarming, never cringe.`,
      `- subtext <= 32 chars, uppercase starting with "MORGAN • ".`,
      `- Never mention private or locked chats. Never output null/undefined.`,
      avoidBlock ? `DO NOT REPEAT these recent notifications/hashes:\n- ${avoidBlock}` : "",
      `Return ONLY valid JSON with no markdown fences.`,
    ].filter(Boolean).join("\n");

    for (const model of modelsToTry) {
      const rawText = await callGeminiModel(apiKey, model, prompt);
      if (!rawText) continue;
      const parsed = parseGeminiVariationsJson(
        rawText,
        defaultBadge,
        defaultDeepLink,
        defaultSubtext,
      );
      if (parsed.length > 0) {
        // Top up from local bank if Gemini returned fewer than requested.
        if (parsed.length < count) {
          const extras = selectFallbackVariations(
            params.mood,
            params.clock,
            count - parsed.length,
            new Set(parsed.map((p) => `${p.title.toLowerCase()}|${p.body.toLowerCase()}`)),
            params.baseTitle ?? "",
          );
          parsed.push(...extras);
        }
        return { variations: parsed.slice(0, count), modelUsed: model };
      }
    }
  }

  const fallback = selectFallbackVariations(
    params.mood,
    params.clock,
    count,
    new Set((params.avoidList ?? []).map((x) => x.toLowerCase())),
    `${params.baseTitle ?? ""}|${params.customInstruction ?? ""}`,
  );
  return { variations: fallback, modelUsed: "local-curated-bank" };
}

// ---------------------------------------------------------------------------
// User & config loading
// ---------------------------------------------------------------------------

const USER_MASK_FIELDS = [
  "displayName",
  "username",
  "fcmToken",
  "fcmTokens",
  "notificationProfile",
  "ludoStats",
  "ludoMatchesPlayed",
  "ludoWins",
  "chessStats",
  "strikePitchStats",
  "lastActiveAt",
  "lastSeen",
];

function parseUserDoc(uid: string, data: Record<string, unknown>): UserNotificationRecord {
  const np = (
    data.notificationProfile &&
    typeof data.notificationProfile === "object" &&
    !Array.isArray(data.notificationProfile)
  )
    ? (data.notificationProfile as Record<string, unknown>)
    : {};

  const displayName = String(data.displayName ?? "").trim() ||
    String(data.username ?? "").trim();
  const npFirst = String(np.firstName ?? "").trim();
  const rawFirst = npFirst || displayName.split(/\s+/)[0] || "Friend";
  const firstName = /^(null|undefined)$/i.test(rawFirst) ? "Friend" : rawFirst;
  const fullName = displayName && !/^(null|undefined)$/i.test(displayName)
    ? displayName
    : firstName;

  const ludoStats = (data.ludoStats as Record<string, unknown> | undefined) ?? {};
  const chessStats = (data.chessStats as Record<string, unknown> | undefined) ?? {};
  const strikeStats = (data.strikePitchStats as Record<string, unknown> | undefined) ?? {};

  const npGamesTotal = toNonNegInt(np.gamesPlayedTotal, 0);
  const npWinsTotal = toNonNegInt(np.gamesWonTotal, 0);
  const fallbackGamesTotal =
    Math.max(toNonNegInt(ludoStats.gamesPlayed), toNonNegInt(data.ludoMatchesPlayed)) +
    toNonNegInt(chessStats.gamesPlayed) +
    toNonNegInt(strikeStats.gamesPlayed);
  const fallbackWinsTotal =
    Math.max(toNonNegInt(ludoStats.gamesWon), toNonNegInt(data.ludoWins)) +
    toNonNegInt(chessStats.wins) +
    toNonNegInt(strikeStats.wins);

  const tokensSet = new Set<string>();
  if (typeof data.fcmToken === "string" && data.fcmToken.trim()) {
    tokensSet.add(data.fcmToken.trim());
  }
  if (Array.isArray(data.fcmTokens)) {
    for (const tok of data.fcmTokens) {
      if (typeof tok === "string" && tok.trim()) {
        tokensSet.add(tok.trim());
      }
    }
  }

  const recentRaw = Array.isArray(np.recentNotificationHashes)
    ? np.recentNotificationHashes
    : [];
  const recentNotificationHashes = recentRaw
    .filter((v): v is string => typeof v === "string" && v.trim().length > 0)
    .slice(-MAX_RECENT_HASHES);
  const recentTitlesRaw = Array.isArray(np.recentNotificationTitles)
    ? np.recentNotificationTitles
    : [];
  const recentNotificationTitles = recentTitlesRaw
    .filter((v): v is string => typeof v === "string" && v.trim().length > 0)
    .slice(-10);

  return {
    uid,
    displayName,
    firstName,
    fullName,
    timezoneOffsetMin: clampInt(np.timezoneOffsetMin, -720, 840, IST_OFFSET_MIN),
    lastChatSentAtMs: toEpochMs(np.lastChatSentAtMs),
    lastGamePlayedAtMs: toEpochMs(np.lastGamePlayedAtMs),
    lastAppOpenAtMs: toEpochMs(np.lastAppOpenAtMs) ||
      toEpochMs(data.lastActiveAt) ||
      toEpochMs(data.lastSeen),
    gamesPlayedTotal: npGamesTotal > 0 ? npGamesTotal : fallbackGamesTotal,
    gamesWonTotal: npGamesTotal > 0 ? npWinsTotal : Math.max(npWinsTotal, fallbackWinsTotal),
    gamesPlayed7d: toNonNegInt(np.gamesPlayed7d, 0),
    gamesWon7d: toNonNegInt(np.gamesWon7d, 0),
    favoriteGame: normalizeGameName(np.favoriteGame),
    enableMorningGreeting: np.enableMorningGreeting !== false,
    enableFunAndSeasonal: np.enableFunAndSeasonal !== false,
    enableActivityNudges: np.enableActivityNudges !== false,
    quietHoursEnabled: np.quietHoursEnabled !== false,
    quietHoursStartHour: clampInt(np.quietHoursStartHour, 0, 23, 22),
    quietHoursStartMinute: clampInt(np.quietHoursStartMinute, 0, 59, 30),
    quietHoursEndHour: clampInt(np.quietHoursEndHour, 0, 23, 7),
    dailyAutoCount: toNonNegInt(np.dailyAutoCount, 0),
    dailyAutoDateIst: String(np.dailyAutoDateIst ?? ""),
    lastMorningDateIst: String(np.lastMorningDateIst ?? ""),
    lastNudgeDateIst: String(np.lastNudgeDateIst ?? ""),
    lastEveningDateIst: String(np.lastEveningDateIst ?? ""),
    recentNotificationHashes,
    recentNotificationTitles,
    tokens: [...tokensSet],
  };
}

async function loadAutopilotConfig(
  sa: ServiceAccount,
  accessToken: string,
): Promise<AutopilotConfig> {
  const doc = await firestoreGetDoc(sa, accessToken, "notificationConfig/autopilot")
    .catch(() => null);
  const d = doc?.data ?? {};
  return {
    dailyAutoCap: clampInt(d.dailyAutoCap, 1, 3, 3),
    morningEnabled: d.morningEnabled !== false,
    morningHourIst: clampInt(d.morningHourIst, 0, 23, 8),
    morningMinuteIst: clampInt(d.morningMinuteIst, 0, 59, 0),
    nudgeEnabled: d.nudgeEnabled !== false,
    nudgeHourIst: clampInt(d.nudgeHourIst, 0, 23, 16),
    nudgeMinuteIst: clampInt(d.nudgeMinuteIst, 0, 59, 30),
    inactivityThresholdDays: clampInt(d.inactivityThresholdDays, 1, 30, 2),
    eveningEnabled: d.eveningEnabled !== false,
    eveningHourIst: clampInt(d.eveningHourIst, 0, 23, 20),
    eveningMinuteIst: clampInt(d.eveningMinuteIst, 0, 59, 30),
    geminiModel: String(d.geminiModel ?? "").trim() ||
      Deno.env.get("GEMINI_MODEL")?.trim() ||
      DEFAULT_GEMINI_MODEL,
    lastHeartbeatAtMs: toEpochMs(d.lastHeartbeatAtMs),
  };
}

function parseScheduleDoc(id: string, d: Record<string, unknown>): NotificationScheduleDoc {
  const ctaStr = String(d.cta ?? "").trim().toLowerCase();
  const deepLink = normalizeDeepLink(d.deepLink ?? ctaStr, "open_app");
  const ctaLabel = clampText(d.ctaLabel, 22) || defaultCtaLabelForLink(deepLink);
  const daysRaw = Array.isArray(d.daysOfWeek) ? d.daysOfWeek : [];
  const targetsRaw = Array.isArray(d.targetUids) ? d.targetUids : [];
  return {
    id,
    title: String(d.title ?? "").trim(),
    body: String(d.body ?? "").trim(),
    subtext: String(d.subtext ?? "").trim(),
    frequency: String(d.frequency ?? "DAILY").trim().toUpperCase(),
    intervalValue: clampInt(d.intervalValue, 1, 365, 1),
    everyNHours: d.everyNHours !== undefined && d.everyNHours !== null && Number(d.everyNHours) > 0
      ? clampInt(d.everyNHours, 1, 720, 6)
      : undefined,
    everyNDays: d.everyNDays !== undefined && d.everyNDays !== null && Number(d.everyNDays) > 0
      ? clampInt(d.everyNDays, 1, 365, 2)
      : undefined,
    daysOfWeek: daysRaw.map((x) => clampInt(x, 1, 7, 0)).filter((x) => x >= 1 && x <= 7),
    istHour: clampInt(d.istHour, 0, 23, 8),
    istMinute: clampInt(d.istMinute, 0, 59, 0),
    oneTimeDateIst: String(d.oneTimeDateIst ?? "").trim(),
    audience: normalizeAudience(d.audience, "ALL"),
    targetUids: targetsRaw.filter((u): u is string => typeof u === "string" && validId(u)),
    badgeIcon: normalizeBadgeIcon(d.badgeIcon, "SUN"),
    cta: String(d.cta ?? ""),
    ctaLabel,
    deepLink,
    aiDynamicRewrite: d.aiDynamicRewrite !== false,
    aiMood: String(d.aiMood ?? "MORNING").trim() || "MORNING",
    customInstruction: String(d.customInstruction ?? "").trim(),
    allowDuringQuietHours: d.allowDuringQuietHours === true,
    priorityOverride: d.priorityOverride === true,
    status: String(d.status ?? "ACTIVE").trim().toUpperCase(),
    nextRunAtMs: toEpochMs(d.nextRunAtMs),
    lastSentAtMs: toEpochMs(d.lastSentAtMs),
    lastSentCount: toNonNegInt(d.lastSentCount, 0),
    totalSentRuns: toNonNegInt(d.totalSentRuns, 0),
  };
}

function matchesAudience(
  user: UserNotificationRecord,
  audience: AudienceType,
  targetUids: Set<string>,
  nowMs: number,
  thresholdDays: number,
): boolean {
  switch (audience) {
    case "SPECIFIC_USERS":
      return targetUids.has(user.uid);
    case "INACTIVE_CHAT": {
      const d = daysSince(user.lastChatSentAtMs, nowMs);
      return d === null ? user.lastAppOpenAtMs > 0 : d >= thresholdDays;
    }
    case "INACTIVE_GAME": {
      const d = daysSince(user.lastGamePlayedAtMs, nowMs);
      return d === null ? user.lastAppOpenAtMs > 0 : d >= thresholdDays;
    }
    case "ACTIVE_PLAYERS":
      return user.gamesPlayed7d >= 1 ||
        (user.lastGamePlayedAtMs > 0 && nowMs - user.lastGamePlayedAtMs <= 7 * MS_PER_DAY);
    case "ALL":
    default:
      return true;
  }
}

// ---------------------------------------------------------------------------
// FCM HTTP v1 sender (data-only, HIGH priority, 60s TTL, zero client DB fetch)
// ---------------------------------------------------------------------------

interface PreparedPush {
  uid: string;
  tokens: string[];
  data: Record<string, string>;
  hash: string;
  profileUpdates?: Record<string, unknown>;
}

async function sendPreparedPushes(
  sa: ServiceAccount,
  accessToken: string,
  pushes: PreparedPush[],
): Promise<{
  sentUsers: number;
  failedUsers: number;
  deliveredTokens: number;
  failedTokens: number;
  prunedTokens: number;
  succeededUids: Set<string>;
}> {
  const fcmEndpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const jobs: { uid: string; token: string; data: Record<string, string> }[] = [];
  const tokenOwners = new Map<string, Set<string>>();

  for (const push of pushes) {
    for (const token of push.tokens) {
      if (!token) continue;
      jobs.push({ uid: push.uid, token, data: push.data });
      const owners = tokenOwners.get(token) ?? new Set<string>();
      owners.add(push.uid);
      tokenOwners.set(token, owners);
      if (jobs.length >= MAX_TOKENS_CAP) break;
    }
    if (jobs.length >= MAX_TOKENS_CAP) break;
  }

  const deadTokens: string[] = [];
  const succeededUids = new Set<string>();
  let deliveredTokens = 0;
  let failedTokens = 0;

  for (let offset = 0; offset < jobs.length; offset += MAX_FCM_BATCH) {
    const batch = jobs.slice(offset, offset + MAX_FCM_BATCH);
    await Promise.all(
      batch.map(async (job) => {
        try {
          const resp = await fetch(fcmEndpoint, {
            method: "POST",
            headers: {
              Authorization: `Bearer ${accessToken}`,
              "Content-Type": "application/json; charset=UTF-8",
            },
            body: JSON.stringify({
              message: {
                token: job.token,
                data: job.data,
                android: {
                  priority: "HIGH",
                  ttl: "60s",
                },
              },
            }),
          });
          if (resp.ok) {
            await resp.body?.cancel();
            deliveredTokens++;
            succeededUids.add(job.uid);
          } else {
            failedTokens++;
            if (resp.status === 404 || resp.status === 400) {
              const errText = await resp.text().catch(() => "");
              if (resp.status === 404 || errText.includes("UNREGISTERED")) {
                deadTokens.push(job.token);
              }
            } else {
              await resp.body?.cancel();
            }
          }
        } catch {
          failedTokens++;
        }
      }),
    );
  }

  const prunedTokens = await pruneDeadTokens(sa, accessToken, deadTokens, tokenOwners);
  const uniquePushUids = new Set(pushes.map((p) => p.uid));
  const sentUsers = succeededUids.size;
  const failedUsers = Math.max(0, uniquePushUids.size - sentUsers);
  return {
    sentUsers,
    failedUsers,
    deliveredTokens,
    failedTokens,
    prunedTokens,
    succeededUids,
  };
}

function buildFcmDataPayload(params: {
  category: SmartCategory;
  title: string;
  body: string;
  subtext: string;
  badgeIcon: BadgeIcon;
  ctaLabel: string;
  deepLink: DeepLink;
  notificationHash: string;
  allowDuringQuietHours: boolean;
  notificationId: string;
  priorityOverride: boolean;
  nowMs: number;
}): Record<string, string> {
  const sentAtMs = String(params.nowMs);
  // Strictly string values for every key (FCM HTTP v1 rejects non-strings).
  return {
    type: "SMART_NOTIFICATION",
    category: params.category,
    title: params.title,
    body: params.body,
    subtext: params.subtext,
    badgeIcon: params.badgeIcon,
    ctaLabel: params.ctaLabel,
    deepLink: params.deepLink,
    notificationHash: params.notificationHash,
    allowDuringQuietHours: String(params.allowDuringQuietHours),
    notificationId: params.notificationId,
    priorityOverride: String(params.priorityOverride),
    sentAtMs,
    timestamp: sentAtMs,
    priority: "high",
    dataOnly: "true",
  };
}

// ---------------------------------------------------------------------------
// Dual logging: Firestore notificationLogs/{logId} + Supabase cron_notification_logs
// ---------------------------------------------------------------------------

interface RunLogPayload {
  id: string;
  ranAtMs: number;
  mode: SmartMode;
  sentCount: number;
  skippedCount: number;
  failedCount: number;
  aiModelUsed: string;
  sampleTitle: string;
  sampleBody: string;
  status: "OK" | "PARTIAL" | "SKIPPED" | "ERROR";
  error: string;
  metadata?: Record<string, unknown>;
}

async function persistRunLog(
  sa: ServiceAccount,
  accessToken: string,
  log: RunLogPayload,
): Promise<void> {
  // 1. Firestore notificationLogs/{logId} (consumed by Admin Studio Tab 3)
  await firestoreSetDoc(sa, accessToken, `notificationLogs/${log.id}`, {
    id: log.id,
    ranAtMs: log.ranAtMs,
    mode: log.mode,
    sentCount: log.sentCount,
    skippedCount: log.skippedCount,
    failedCount: log.failedCount,
    aiModelUsed: log.aiModelUsed,
    sampleTitle: log.sampleTitle,
    sampleBody: log.sampleBody,
    status: log.status,
    error: log.error,
  }).catch(() => {});

  // 2. Supabase public.cron_notification_logs (when env vars configured)
  const supabaseUrl = (Deno.env.get("SUPABASE_URL") ?? "").trim().replace(/\/$/, "");
  const serviceRoleKey = (Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "").trim();
  if (!supabaseUrl || !serviceRoleKey) return;

  try {
    const resp = await fetch(`${supabaseUrl}/rest/v1/cron_notification_logs`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
        Prefer: "return=minimal",
      },
      body: JSON.stringify({
        ran_at: new Date(log.ranAtMs).toISOString(),
        ran_at_ms: log.ranAtMs,
        mode: log.mode,
        sent_count: log.sentCount,
        skipped_count: log.skippedCount,
        failed_count: log.failedCount,
        ai_model_used: log.aiModelUsed,
        sample_title: log.sampleTitle,
        sample_body: log.sampleBody,
        status: log.status,
        error: log.error,
        metadata: log.metadata ?? {},
      }),
    });
    await resp.body?.cancel();
  } catch {
    // Non-fatal: Firestore log already recorded.
  }
}

async function pickNonRepeatingVariation(
  pool: NotificationVariation[],
  user: UserNotificationRecord,
  nowMs: number,
  useWeeklyStats: boolean,
): Promise<{
  variation: NotificationVariation;
  title: string;
  body: string;
  subtext: string;
  hash: string;
}> {
  const recentSet = new Set(user.recentNotificationHashes);
  let fallbackCandidate: {
    variation: NotificationVariation;
    title: string;
    body: string;
    subtext: string;
    hash: string;
  } | null = null;

  for (const variation of pool) {
    const title = clampText(
      resolveTemplate(variation.title, user, nowMs, { useWeeklyStats }),
      48,
    );
    const body = clampText(
      resolveTemplate(variation.body, user, nowMs, { useWeeklyStats }),
      140,
    );
    const subtext = clampText(
      resolveTemplate(variation.subtext, user, nowMs, { useWeeklyStats }).toUpperCase(),
      36,
    );
    const hash = await computeNotificationHash(title, body);
    const candidate = { variation, title, body, subtext, hash };
    if (!fallbackCandidate) fallbackCandidate = candidate;
    if (!recentSet.has(hash)) return candidate;
  }
  return fallbackCandidate!;
}

// ---------------------------------------------------------------------------
// Mode handlers
// ---------------------------------------------------------------------------

async function handleAiPreview(body: SmartRequestBody): Promise<Response> {
  const nowMs = Date.now();
  const clock = getLocalClock(nowMs, IST_OFFSET_MIN);
  const mood = String(body.aiMood ?? "MORNING").trim() || "MORNING";
  const generated = await generateFreshNotificationCopy({
    mood,
    count: 3,
    clock,
    customInstruction: body.customInstruction,
    baseTitle: body.title,
    baseBody: body.body,
    defaultBadge: body.badgeIcon ? normalizeBadgeIcon(body.badgeIcon) : undefined,
    defaultDeepLink: body.deepLink ? normalizeDeepLink(body.deepLink) : undefined,
  });

  const variations = generated.variations.slice(0, 3).map((v) => ({
    title: clampText(toSlashPreviewStyle(v.title), 48),
    body: clampText(toSlashPreviewStyle(v.body), 140),
    subtext: clampText(v.subtext.toUpperCase(), 36),
    badgeIcon: v.badgeIcon,
    ctaLabel: clampText(v.ctaLabel, 22),
    deepLink: v.deepLink,
  }));

  return jsonResponse({
    ok: true,
    mode: "AI_PREVIEW",
    variations,
    modelUsed: generated.modelUsed,
  });
}

async function handleSendNow(
  sa: ServiceAccount,
  accessToken: string,
  body: SmartRequestBody,
): Promise<Response> {
  const nowMs = Date.now();
  const clock = getLocalClock(nowMs, IST_OFFSET_MIN);
  const logId = `send_${nowMs}_${crypto.randomUUID().slice(0, 8)}`;

  const rawTitle = String(body.title ?? "").trim();
  const rawBody = String(body.body ?? "").trim();
  if ((!rawTitle || !rawBody) && !body.useAiRewrite) {
    return jsonResponse({ ok: false, error: "Title and body are required." }, 400);
  }

  const audience = normalizeAudience(body.audience, "ALL");
  const targetUids = new Set(
    (Array.isArray(body.targetUids) ? body.targetUids : []).filter(validId),
  );
  if (audience === "SPECIFIC_USERS" && targetUids.size === 0) {
    return jsonResponse({ ok: false, error: "No target users specified." }, 400);
  }

  const priorityOverride = body.priorityOverride === true;
  const allowDuringQuietHours = body.allowDuringQuietHours === true || priorityOverride;
  const category = normalizeCategory(body.category, "MORGAN_ADMIN");
  const deepLink = normalizeDeepLink(body.deepLink ?? body.cta, "open_app");
  const ctaLabel = clampText(body.ctaLabel, 22) || defaultCtaLabelForLink(deepLink);
  const badgeIcon = normalizeBadgeIcon(body.badgeIcon, "SUN");
  const subtext = clampText(body.subtext, 36).toUpperCase() || "MORGAN • UPDATE";
  const thresholdDays = clampInt(body.inactivityThresholdDays, 1, 30, 2);

  let variationPool: NotificationVariation[] = [];
  let aiModelUsed = "manual";
  if (body.useAiRewrite) {
    const gen = await generateFreshNotificationCopy({
      mood: body.aiMood ?? "ADMIN_BROADCAST",
      count: 6,
      clock,
      customInstruction: body.customInstruction,
      baseTitle: rawTitle,
      baseBody: rawBody,
      defaultBadge: badgeIcon,
      defaultDeepLink: deepLink,
    });
    variationPool = gen.variations;
    aiModelUsed = gen.modelUsed;
  } else {
    variationPool = [
      { title: rawTitle, body: rawBody, subtext, badgeIcon, ctaLabel, deepLink },
    ];
  }

  const userDocs = await firestoreListCollection(
    sa,
    accessToken,
    "users",
    USER_MASK_FIELDS,
  );
  const users = userDocs.map((d) => parseUserDoc(d.id, d.data));
  const isSingleSelfTest = audience === "SPECIFIC_USERS" &&
    targetUids.size === 1 &&
    targetUids.has(adminUid());

  const pushes: PreparedPush[] = [];
  let skippedCount = 0;
  let sampleTitle = "";
  let sampleBody = "";

  for (const user of users) {
    if (!matchesAudience(user, audience, targetUids, nowMs, thresholdDays)) continue;
    if (!user.tokens.length) {
      skippedCount++;
      continue;
    }
    if (!isSingleSelfTest && isInQuietHours(user, nowMs, allowDuringQuietHours)) {
      skippedCount++;
      continue;
    }

    const chosen = body.useAiRewrite
      ? await pickNonRepeatingVariation(variationPool, user, nowMs, false)
      : {
        variation: variationPool[0],
        title: clampText(resolveTemplate(rawTitle, user, nowMs), 48),
        body: clampText(resolveTemplate(rawBody, user, nowMs), 140),
        subtext: clampText(resolveTemplate(subtext, user, nowMs).toUpperCase(), 36),
        hash: await computeNotificationHash(
          clampText(resolveTemplate(rawTitle, user, nowMs), 48),
          clampText(resolveTemplate(rawBody, user, nowMs), 140),
        ),
      };

    if (!sampleTitle) {
      sampleTitle = chosen.title;
      sampleBody = chosen.body;
    }
    const notifId = `sn_${nowMs}_${crypto.randomUUID().slice(0, 8)}`;
    pushes.push({
      uid: user.uid,
      tokens: user.tokens,
      hash: chosen.hash,
      data: buildFcmDataPayload({
        category,
        title: chosen.title,
        body: chosen.body,
        subtext: chosen.subtext,
        badgeIcon: chosen.variation.badgeIcon,
        ctaLabel: chosen.variation.ctaLabel,
        deepLink: chosen.variation.deepLink,
        notificationHash: chosen.hash,
        allowDuringQuietHours,
        notificationId: notifId,
        priorityOverride,
        nowMs,
      }),
    });
  }

  const sendRes = await sendPreparedPushes(sa, accessToken, pushes);
  // Record sent hashes so future AI broadcasts avoid repeating them.
  const hashUpdates = pushes
    .filter((p) => sendRes.succeededUids.has(p.uid))
    .slice(0, 200);
  const usersById = new Map(users.map((u) => [u.uid, u]));
  for (let i = 0; i < hashUpdates.length; i += 20) {
    await Promise.all(
      hashUpdates.slice(i, i + 20).map((p) => {
        const u = usersById.get(p.uid);
        if (!u) return Promise.resolve();
        return firestorePatchPaths(sa, accessToken, `users/${p.uid}`, {
          "notificationProfile.recentNotificationHashes": appendRecentHash(
            u.recentNotificationHashes,
            p.hash,
          ),
          "notificationProfile.recentNotificationTitles": appendRecentTitle(
            u.recentNotificationTitles,
            p.data.title ?? "",
          ),
        }).catch(() => {});
      }),
    );
  }

  const status: RunLogPayload["status"] = sendRes.sentUsers > 0
    ? (sendRes.failedUsers > 0 ? "PARTIAL" : "OK")
    : (pushes.length === 0 ? "SKIPPED" : "ERROR");

  await persistRunLog(sa, accessToken, {
    id: logId,
    ranAtMs: nowMs,
    mode: "SEND_NOW",
    sentCount: sendRes.sentUsers,
    skippedCount,
    failedCount: sendRes.failedUsers,
    aiModelUsed,
    sampleTitle,
    sampleBody,
    status,
    error: status === "ERROR" ? "All FCM deliveries failed" : "",
    metadata: {
      audience,
      deliveredTokens: sendRes.deliveredTokens,
      failedTokens: sendRes.failedTokens,
      prunedTokens: sendRes.prunedTokens,
    },
  });

  return jsonResponse({
    ok: status !== "ERROR",
    mode: "SEND_NOW",
    logId,
    sentCount: sendRes.sentUsers,
    skippedCount,
    failedCount: sendRes.failedUsers,
    deliveredTokens: sendRes.deliveredTokens,
    prunedTokens: sendRes.prunedTokens,
    aiModelUsed,
    sampleTitle,
    sampleBody,
    status,
  }, status === "ERROR" ? 502 : 200);
}

function isWithinSlotWindow(
  minutesOfDay: number,
  targetHour: number,
  targetMinute: number,
): boolean {
  const target = targetHour * 60 + targetMinute;
  const delta = minutesOfDay - target;
  return delta >= 0 && delta <= AUTO_SLOT_WINDOW_MIN;
}

function pickNudgeAngle(
  user: UserNotificationRecord,
  nowMs: number,
  thresholdDays: number,
): "INACTIVE_CHAT" | "INACTIVE_GAME" | "WEEKLY_STATS" | "FUN_JOKE" {
  const chatDays = daysSince(user.lastChatSentAtMs, nowMs);
  if (chatDays !== null && chatDays >= thresholdDays) return "INACTIVE_CHAT";
  const gameDays = daysSince(user.lastGamePlayedAtMs, nowMs);
  if (gameDays !== null && gameDays >= thresholdDays) return "INACTIVE_GAME";
  if (user.gamesPlayed7d >= 2) return "WEEKLY_STATS";
  return "FUN_JOKE";
}

const AUTOPILOT_HEARTBEAT_INTERVAL_MS = 6 * 60 * 60 * 1000;
const AUTOPILOT_PRECHECK_BUFFER_BEFORE_MIN = 30;
const AUTOPILOT_PRECHECK_BUFFER_AFTER_MIN = 15;

function isMinutesWithinWrappedWindow(
  minutesOfDay: number,
  targetHour: number,
  targetMinute: number,
  beforeMin: number,
  afterMin: number,
): boolean {
  const target = targetHour * 60 + targetMinute;
  const start = ((target - beforeMin) % 1440 + 1440) % 1440;
  const span = beforeMin + AUTO_SLOT_WINDOW_MIN + afterMin;
  const delta = ((minutesOfDay - start) % 1440 + 1440) % 1440;
  return delta <= span;
}

function isWithinAnyEnabledSlotWindow(
  minutesOfDay: number,
  cfg: AutopilotConfig,
): boolean {
  if (
    cfg.morningEnabled &&
    isMinutesWithinWrappedWindow(
      minutesOfDay,
      cfg.morningHourIst,
      cfg.morningMinuteIst,
      AUTOPILOT_PRECHECK_BUFFER_BEFORE_MIN,
      AUTOPILOT_PRECHECK_BUFFER_AFTER_MIN,
    )
  ) {
    return true;
  }
  if (
    cfg.nudgeEnabled &&
    isMinutesWithinWrappedWindow(
      minutesOfDay,
      cfg.nudgeHourIst,
      cfg.nudgeMinuteIst,
      AUTOPILOT_PRECHECK_BUFFER_BEFORE_MIN,
      AUTOPILOT_PRECHECK_BUFFER_AFTER_MIN,
    )
  ) {
    return true;
  }
  if (
    cfg.eveningEnabled &&
    isMinutesWithinWrappedWindow(
      minutesOfDay,
      cfg.eveningHourIst,
      cfg.eveningMinuteIst,
      AUTOPILOT_PRECHECK_BUFFER_BEFORE_MIN,
      AUTOPILOT_PRECHECK_BUFFER_AFTER_MIN,
    )
  ) {
    return true;
  }
  return false;
}

async function handleAutoDispatch(
  sa: ServiceAccount,
  accessToken: string,
): Promise<Response> {
  const nowMs = Date.now();
  const istClock = getLocalClock(nowMs, IST_OFFSET_MIN);
  const logId = `auto_${nowMs}_${crypto.randomUUID().slice(0, 8)}`;

  const cfg = await loadAutopilotConfig(sa, accessToken);
  if (nowMs - cfg.lastHeartbeatAtMs >= AUTOPILOT_HEARTBEAT_INTERVAL_MS) {
    await firestorePatchPaths(sa, accessToken, "notificationConfig/autopilot", {
      lastHeartbeatAtMs: nowMs,
    }).catch(() => {});
  }

  // Quota guard: skip scanning all `users` and writing idle SKIPPED logs outside enabled IST windows.
  if (!isWithinAnyEnabledSlotWindow(istClock.minutesOfDay, cfg)) {
    return jsonResponse({
      ok: true,
      mode: "AUTO_DISPATCH",
      logId,
      ranAtMs: nowMs,
      slotEvaluated: [],
      sentCount: 0,
      skippedCount: 0,
      failedCount: 0,
      prunedTokens: 0,
      aiModelUsed: "none",
      sampleTitle: "",
      sampleBody: "",
      status: "SKIPPED",
      reason: "outside_active_slot_window",
    });
  }

  const userDocs = await firestoreListCollection(
    sa,
    accessToken,
    "users",
    USER_MASK_FIELDS,
  );
  const users = userDocs.map((d) => parseUserDoc(d.id, d.data));

  // Bucket users by which slot is active in THEIR local clock right now.
  const bucketUsers: Record<string, UserNotificationRecord[]> = {
    MORNING: [],
    INACTIVE_CHAT: [],
    INACTIVE_GAME: [],
    WEEKLY_STATS: [],
    FUN_JOKE: [],
    EVENING: [],
  };
  const userSlotAssignment = new Map<string, { slot: AutoSlotKey; bucket: string; category: SmartCategory; allowQuiet: boolean; localDate: string; resetDaily: boolean }>();

  let skippedCount = 0;

  for (const user of users) {
    if (!user.tokens.length) {
      skippedCount++;
      continue;
    }
    const local = getLocalClock(nowMs, user.timezoneOffsetMin);
    const dailyReset = user.dailyAutoDateIst !== local.dateStr;
    const effectiveDailyCount = dailyReset ? 0 : user.dailyAutoCount;
    if (effectiveDailyCount >= cfg.dailyAutoCap) {
      skippedCount++;
      continue;
    }

    let slot: AutoSlotKey | null = null;
    if (
      cfg.morningEnabled &&
      user.lastMorningDateIst !== local.dateStr &&
      isWithinSlotWindow(local.minutesOfDay, cfg.morningHourIst, cfg.morningMinuteIst)
    ) {
      slot = "MORNING";
    } else if (
      cfg.nudgeEnabled &&
      user.lastNudgeDateIst !== local.dateStr &&
      isWithinSlotWindow(local.minutesOfDay, cfg.nudgeHourIst, cfg.nudgeMinuteIst)
    ) {
      slot = "NUDGE";
    } else if (
      cfg.eveningEnabled &&
      user.lastEveningDateIst !== local.dateStr &&
      isWithinSlotWindow(local.minutesOfDay, cfg.eveningHourIst, cfg.eveningMinuteIst)
    ) {
      slot = "EVENING";
    }

    if (!slot) continue;

    // Allow Jan 1 New Year morning/greeting even if a user configured extended quiet hours.
    const allowQuiet = local.month === 1 && local.day === 1 && slot === "MORNING";
    if (isInQuietHours(user, nowMs, allowQuiet)) {
      skippedCount++;
      continue;
    }

    if (slot === "MORNING") {
      if (!user.enableMorningGreeting && !local.isNewYearWindow) {
        skippedCount++;
        continue;
      }
      const cat: SmartCategory = local.isNewYearWindow ? "MORGAN_FUN" : "MORGAN_MORNING";
      bucketUsers.MORNING.push(user);
      userSlotAssignment.set(user.uid, {
        slot,
        bucket: "MORNING",
        category: cat,
        allowQuiet,
        localDate: local.dateStr,
        resetDaily: dailyReset,
      });
    } else if (slot === "NUDGE") {
      const angle = pickNudgeAngle(user, nowMs, cfg.inactivityThresholdDays);
      const isStatsOrNudge = angle !== "FUN_JOKE";
      if (isStatsOrNudge && !user.enableActivityNudges) {
        skippedCount++;
        continue;
      }
      if (!isStatsOrNudge && !user.enableFunAndSeasonal) {
        skippedCount++;
        continue;
      }
      bucketUsers[angle].push(user);
      userSlotAssignment.set(user.uid, {
        slot,
        bucket: angle,
        category: isStatsOrNudge ? "MORGAN_STATS" : "MORGAN_FUN",
        allowQuiet: false,
        localDate: local.dateStr,
        resetDaily: dailyReset,
      });
    } else {
      if (!user.enableFunAndSeasonal) {
        skippedCount++;
        continue;
      }
      bucketUsers.EVENING.push(user);
      userSlotAssignment.set(user.uid, {
        slot,
        bucket: "EVENING",
        category: "MORGAN_FUN",
        allowQuiet: false,
        localDate: local.dateStr,
        resetDaily: dailyReset,
      });
    }
  }

  // Batch Gemini call: at most 1 call per active bucket (6-8 variations shared across users).
  const pools: Record<string, NotificationVariation[]> = {};
  const modelsUsed = new Set<string>();

  const bucketMoodMap: Record<string, string> = {
    MORNING: istClock.isNewYearWindow ? "NEW_YEAR" : "MORNING",
    INACTIVE_CHAT: "INACTIVE_CHAT",
    INACTIVE_GAME: "INACTIVE_GAME",
    WEEKLY_STATS: "WEEKLY_STATS",
    FUN_JOKE: istClock.season === "Winter" ? "WINTER_JOKE" : "FUN_JOKE",
    EVENING: istClock.holiday
      ? istClock.holiday.toUpperCase().replace(/[^A-Z0-9]+/g, "_")
      : istClock.isWeekend
      ? "WEEKEND_PARTY"
      : "EVENING_CHALLENGE",
  };

  for (const [bucket, list] of Object.entries(bucketUsers)) {
    if (!list.length) continue;
    const recentSample = list
      .slice(0, 5)
      .flatMap((u) => [
        ...u.recentNotificationTitles.slice(-2),
        ...(u.recentNotificationTitles.length ? [] : u.recentNotificationHashes.slice(-2)),
      ])
      .slice(-10);
    const sampleUser = list[0];
    const userStatsSample = bucket === "WEEKLY_STATS" && sampleUser
      ? `Example active player: ${sampleUser.gamesPlayed7d} games/7d, ${sampleUser.gamesWon7d} wins/7d, favorite ${sampleUser.favoriteGame}`
      : undefined;
    const gen = await generateFreshNotificationCopy({
      mood: bucketMoodMap[bucket] ?? "FUN_JOKE",
      count: Math.min(8, Math.max(6, Math.min(list.length, 8))),
      clock: istClock,
      preferredModel: cfg.geminiModel,
      userStatsSample,
      avoidList: recentSample,
      defaultDeepLink: bucket === "INACTIVE_CHAT"
        ? "open_chats"
        : bucket === "WEEKLY_STATS"
        ? "view_history"
        : bucket === "INACTIVE_GAME"
        ? "play_ludo"
        : "open_app",
    });
    pools[bucket] = gen.variations;
    modelsUsed.add(gen.modelUsed);
  }

  const pushes: PreparedPush[] = [];
  const usersById = new Map(users.map((u) => [u.uid, u]));
  let sampleTitle = "";
  let sampleBody = "";

  for (const [uid, assignment] of userSlotAssignment.entries()) {
    const user = usersById.get(uid);
    const pool = pools[assignment.bucket];
    if (!user || !pool?.length) continue;
    const useWeekly = assignment.bucket === "WEEKLY_STATS";
    const chosen = await pickNonRepeatingVariation(pool, user, nowMs, useWeekly);
    if (!sampleTitle) {
      sampleTitle = chosen.title;
      sampleBody = chosen.body;
    }

    const nextCount = (assignment.resetDaily ? 0 : user.dailyAutoCount) + 1;
    const slotDateField = assignment.slot === "MORNING"
      ? "notificationProfile.lastMorningDateIst"
      : assignment.slot === "NUDGE"
      ? "notificationProfile.lastNudgeDateIst"
      : "notificationProfile.lastEveningDateIst";

    const notifId = `auto_${assignment.slot.toLowerCase()}_${nowMs}_${crypto.randomUUID().slice(0, 6)}`;
    pushes.push({
      uid,
      tokens: user.tokens,
      hash: chosen.hash,
      data: buildFcmDataPayload({
        category: assignment.category,
        title: chosen.title,
        body: chosen.body,
        subtext: chosen.subtext,
        badgeIcon: chosen.variation.badgeIcon,
        ctaLabel: chosen.variation.ctaLabel,
        deepLink: chosen.variation.deepLink,
        notificationHash: chosen.hash,
        allowDuringQuietHours: assignment.allowQuiet,
        notificationId: notifId,
        priorityOverride: false,
        nowMs,
      }),
      profileUpdates: {
        "notificationProfile.dailyAutoCount": nextCount,
        "notificationProfile.dailyAutoDateIst": assignment.localDate,
        "notificationProfile.recentNotificationHashes": appendRecentHash(
          user.recentNotificationHashes,
          chosen.hash,
        ),
        "notificationProfile.recentNotificationTitles": appendRecentTitle(
          user.recentNotificationTitles,
          chosen.title,
        ),
        [slotDateField]: assignment.localDate,
      },
    });
  }

  const sendRes = pushes.length
    ? await sendPreparedPushes(sa, accessToken, pushes)
    : {
      sentUsers: 0,
      failedUsers: 0,
      deliveredTokens: 0,
      failedTokens: 0,
      prunedTokens: 0,
      succeededUids: new Set<string>(),
    };

  const successfulPushes = pushes.filter(
    (p) => sendRes.succeededUids.has(p.uid) && p.profileUpdates,
  );
  for (let i = 0; i < successfulPushes.length; i += 20) {
    await Promise.all(
      successfulPushes.slice(i, i + 20).map((p) =>
        firestorePatchPaths(sa, accessToken, `users/${p.uid}`, p.profileUpdates!)
          .catch(() => {})
      ),
    );
  }

  const activeSlots = Object.entries(bucketUsers)
    .filter(([, arr]) => arr.length > 0)
    .map(([k]) => k);
  const aiModelUsed = modelsUsed.size ? [...modelsUsed].join(",") : "none";
  const status: RunLogPayload["status"] = sendRes.sentUsers > 0
    ? (sendRes.failedUsers > 0 ? "PARTIAL" : "OK")
    : (pushes.length === 0 ? "SKIPPED" : "ERROR");

  if (status !== "SKIPPED" || pushes.length > 0 || sendRes.failedUsers > 0) {
    await persistRunLog(sa, accessToken, {
      id: logId,
      ranAtMs: nowMs,
      mode: "AUTO_DISPATCH",
      sentCount: sendRes.sentUsers,
      skippedCount,
      failedCount: sendRes.failedUsers,
      aiModelUsed,
      sampleTitle,
      sampleBody,
      status,
      error: status === "ERROR" ? "All auto-dispatch FCM deliveries failed" : "",
      metadata: {
        istDate: istClock.dateStr,
        activeSlots,
        prunedTokens: sendRes.prunedTokens,
      },
    });
  }

  return jsonResponse({
    ok: status !== "ERROR",
    mode: "AUTO_DISPATCH",
    logId,
    ranAtMs: nowMs,
    slotEvaluated: activeSlots,
    sentCount: sendRes.sentUsers,
    skippedCount,
    failedCount: sendRes.failedUsers,
    prunedTokens: sendRes.prunedTokens,
    aiModelUsed,
    sampleTitle,
    sampleBody,
    status,
  });
}

async function handleProcessSchedules(
  sa: ServiceAccount,
  accessToken: string,
  body: SmartRequestBody,
  caller: "CRON" | "ADMIN",
): Promise<Response> {
  const nowMs = Date.now();
  const istClock = getLocalClock(nowMs, IST_OFFSET_MIN);
  const logId = `sched_${nowMs}_${crypto.randomUUID().slice(0, 8)}`;

  const requestedScheduleId = body.scheduleId && validId(body.scheduleId)
    ? body.scheduleId
    : "";

  let rawSchedules: { id: string; data: Record<string, unknown> }[] = [];
  if (requestedScheduleId && caller === "ADMIN") {
    const single = await firestoreGetDoc(
      sa,
      accessToken,
      `notificationSchedules/${requestedScheduleId}`,
    );
    if (!single) {
      return jsonResponse({ ok: false, error: "Schedule not found." }, 404);
    }
    rawSchedules = [single];
  } else {
    // Single-field EQUAL query uses Firestore's automatic index (no composite index needed).
    rawSchedules = await firestoreRunQueryByEquality(
      sa,
      accessToken,
      "notificationSchedules",
      "status",
      "ACTIVE",
      50,
    );
  }

  const dueSchedules = rawSchedules
    .map((d) => parseScheduleDoc(d.id, d.data))
    .filter((s) => {
      if (requestedScheduleId && caller === "ADMIN") return s.id === requestedScheduleId;
      return s.status === "ACTIVE" && s.nextRunAtMs > 0 && s.nextRunAtMs <= nowMs;
    });

  if (!dueSchedules.length) {
    return jsonResponse({
      ok: true,
      mode: "PROCESS_SCHEDULES",
      logId,
      ranAtMs: nowMs,
      schedulesProcessed: 0,
      sentCount: 0,
      skippedCount: 0,
      failedCount: 0,
      prunedTokens: 0,
      aiModelUsed: "none",
      sampleTitle: "",
      sampleBody: "",
      status: "SKIPPED",
      results: [],
    });
  }

  const cfg = await loadAutopilotConfig(sa, accessToken);
  const userDocs = await firestoreListCollection(
    sa,
    accessToken,
    "users",
    USER_MASK_FIELDS,
  );
  const users = userDocs.map((d) => parseUserDoc(d.id, d.data));
  const usersById = new Map(users.map((u) => [u.uid, u]));

  let totalSent = 0;
  let totalSkipped = 0;
  let totalFailed = 0;
  let totalPruned = 0;
  let sampleTitle = "";
  let sampleBody = "";
  const modelsUsed = new Set<string>();
  const scheduleResults: Record<string, unknown>[] = [];

  for (const schedule of dueSchedules) {
    const targetUids = new Set(schedule.targetUids);
    const subtext = clampText(schedule.subtext, 36).toUpperCase() ||
      (schedule.aiMood.toUpperCase().includes("MORNING")
        ? "MORGAN • GOOD MORNING"
        : schedule.aiMood.toUpperCase().includes("NEW_YEAR")
        ? `MORGAN • NEW YEAR ${istClock.month === 12 ? istClock.year + 1 : istClock.year}`
        : "MORGAN • SCHEDULED");

    let variationPool: NotificationVariation[] = [];
    if (schedule.aiDynamicRewrite) {
      const gen = await generateFreshNotificationCopy({
        mood: schedule.aiMood || "MORNING",
        count: 6,
        clock: istClock,
        customInstruction: schedule.customInstruction,
        baseTitle: schedule.title,
        baseBody: schedule.body,
        preferredModel: cfg.geminiModel,
        defaultBadge: schedule.badgeIcon,
        defaultDeepLink: schedule.deepLink,
      });
      variationPool = gen.variations;
      modelsUsed.add(gen.modelUsed);
    } else {
      variationPool = [{
        title: schedule.title,
        body: schedule.body,
        subtext,
        badgeIcon: schedule.badgeIcon,
        ctaLabel: schedule.ctaLabel,
        deepLink: schedule.deepLink,
      }];
      modelsUsed.add("static-template");
    }

    const cat: SmartCategory = schedule.aiMood.toUpperCase().includes("MORNING")
      ? "MORGAN_MORNING"
      : schedule.aiMood.toUpperCase().includes("STAT") ||
        schedule.audience === "INACTIVE_CHAT" ||
        schedule.audience === "INACTIVE_GAME"
      ? "MORGAN_STATS"
      : "MORGAN_FUN";

    const pushes: PreparedPush[] = [];
    let schedSkipped = 0;

    for (const user of users) {
      if (
        !matchesAudience(
          user,
          schedule.audience,
          targetUids,
          nowMs,
          cfg.inactivityThresholdDays,
        )
      ) {
        continue;
      }
      if (!user.tokens.length) {
        schedSkipped++;
        continue;
      }
      if (isInQuietHours(user, nowMs, schedule.allowDuringQuietHours || schedule.priorityOverride)) {
        schedSkipped++;
        continue;
      }

      const chosen = await pickNonRepeatingVariation(
        variationPool,
        user,
        nowMs,
        schedule.aiMood.toUpperCase().includes("STAT"),
      );
      if (!sampleTitle) {
        sampleTitle = chosen.title;
        sampleBody = chosen.body;
      }
      const notifId = `sch_${schedule.id}_${nowMs}_${crypto.randomUUID().slice(0, 6)}`;
      pushes.push({
        uid: user.uid,
        tokens: user.tokens,
        hash: chosen.hash,
        data: buildFcmDataPayload({
          category: cat,
          title: chosen.title,
          body: chosen.body,
          subtext: chosen.subtext,
          badgeIcon: chosen.variation.badgeIcon,
          ctaLabel: chosen.variation.ctaLabel,
          deepLink: chosen.variation.deepLink,
          notificationHash: chosen.hash,
          allowDuringQuietHours: schedule.allowDuringQuietHours || schedule.priorityOverride,
          notificationId: notifId,
          priorityOverride: schedule.priorityOverride,
          nowMs,
        }),
      });
    }

    const sendRes = pushes.length
      ? await sendPreparedPushes(sa, accessToken, pushes)
      : {
        sentUsers: 0,
        failedUsers: 0,
        deliveredTokens: 0,
        failedTokens: 0,
        prunedTokens: 0,
        succeededUids: new Set<string>(),
      };

    // Update recent hashes for delivered users (keep in-memory list fresh for subsequent schedules).
    const deliveredPushes = pushes.filter((p) => sendRes.succeededUids.has(p.uid));
    for (let i = 0; i < deliveredPushes.length; i += 20) {
      await Promise.all(
        deliveredPushes.slice(i, i + 20).map((p) => {
          const u = usersById.get(p.uid);
          if (!u) return Promise.resolve();
          const updatedHashes = appendRecentHash(u.recentNotificationHashes, p.hash);
          const updatedTitles = appendRecentTitle(u.recentNotificationTitles, p.data.title ?? "");
          u.recentNotificationHashes = updatedHashes;
          u.recentNotificationTitles = updatedTitles;
          return firestorePatchPaths(sa, accessToken, `users/${p.uid}`, {
            "notificationProfile.recentNotificationHashes": updatedHashes,
            "notificationProfile.recentNotificationTitles": updatedTitles,
          }).catch(() => {});
        }),
      );
    }

    const isOneTime = schedule.frequency.toUpperCase() === "ONE_TIME";
    const nextRunAtMs = isOneTime ? 0 : computeNextRunAtMs(schedule, nowMs);
    const nextStatus = isOneTime ? "COMPLETED" : "ACTIVE";
    await firestorePatchPaths(sa, accessToken, `notificationSchedules/${schedule.id}`, {
      lastSentAtMs: nowMs,
      lastSentCount: sendRes.sentUsers,
      totalSentRuns: schedule.totalSentRuns + 1,
      nextRunAtMs,
      status: nextStatus,
    });

    totalSent += sendRes.sentUsers;
    totalSkipped += schedSkipped;
    totalFailed += sendRes.failedUsers;
    totalPruned += sendRes.prunedTokens;
    scheduleResults.push({
      scheduleId: schedule.id,
      sentCount: sendRes.sentUsers,
      skippedCount: schedSkipped,
      failedCount: sendRes.failedUsers,
      nextRunAtMs,
      status: nextStatus,
    });
  }

  const aiModelUsed = modelsUsed.size ? [...modelsUsed].join(",") : "none";
  const status: RunLogPayload["status"] = totalSent > 0
    ? (totalFailed > 0 ? "PARTIAL" : "OK")
    : (totalFailed > 0 ? "ERROR" : "SKIPPED");

  await persistRunLog(sa, accessToken, {
    id: logId,
    ranAtMs: nowMs,
    mode: "PROCESS_SCHEDULES",
    sentCount: totalSent,
    skippedCount: totalSkipped,
    failedCount: totalFailed,
    aiModelUsed,
    sampleTitle,
    sampleBody,
    status,
    error: status === "ERROR" ? "Scheduled FCM deliveries failed" : "",
    metadata: {
      schedulesProcessed: dueSchedules.length,
      prunedTokens: totalPruned,
      scheduleIds: dueSchedules.map((s) => s.id),
    },
  });

  return jsonResponse({
    ok: status !== "ERROR",
    mode: "PROCESS_SCHEDULES",
    logId,
    ranAtMs: nowMs,
    schedulesProcessed: dueSchedules.length,
    sentCount: totalSent,
    skippedCount: totalSkipped,
    failedCount: totalFailed,
    prunedTokens: totalPruned,
    aiModelUsed,
    sampleTitle,
    sampleBody,
    status,
    results: scheduleResults,
  });
}

// ---------------------------------------------------------------------------
// Entrypoint
// ---------------------------------------------------------------------------

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }
  if (req.method !== "POST") {
    return jsonResponse({ ok: false, error: "Method not allowed" }, 405);
  }

  try {
    const body = (await req.json().catch(() => ({}))) as SmartRequestBody;
    const mode = String(body.mode ?? "").trim().toUpperCase() as SmartMode;
    if (
      mode !== "AI_PREVIEW" &&
      mode !== "SEND_NOW" &&
      mode !== "AUTO_DISPATCH" &&
      mode !== "PROCESS_SCHEDULES"
    ) {
      return jsonResponse({ ok: false, error: "Unsupported mode" }, 400);
    }

    const sa = loadServiceAccount();

    if (mode === "AI_PREVIEW" || mode === "SEND_NOW") {
      const auth = await verifyAdminCaller(req, sa.project_id);
      if (auth.status !== 200) {
        return jsonResponse(
          { ok: false, error: auth.status === 403 ? "Forbidden" : "Unauthorized" },
          auth.status,
        );
      }
      if (!checkRateLimit(`${mode}:${auth.uid}`, mode === "AI_PREVIEW" ? 20 : 15, 60_000)) {
        return jsonResponse({ ok: false, error: "Rate limit exceeded" }, 429);
      }
      if (mode === "AI_PREVIEW") {
        return await handleAiPreview(body);
      }
      const accessToken = await getGoogleAccessToken(sa);
      return await handleSendNow(sa, accessToken, body);
    }

    // AUTO_DISPATCH or PROCESS_SCHEDULES
    const auth = await verifyCronOrAdminCaller(req, sa.project_id);
    if (!auth.ok || !auth.caller) {
      return jsonResponse(
        { ok: false, error: auth.status === 403 ? "Forbidden" : "Unauthorized" },
        auth.status,
      );
    }
    const accessToken = await getGoogleAccessToken(sa);
    if (mode === "AUTO_DISPATCH") {
      return await handleAutoDispatch(sa, accessToken);
    }
    return await handleProcessSchedules(sa, accessToken, body, auth.caller);
  } catch (err) {
    console.error(
      "smart-notifications error:",
      err instanceof Error ? err.message : "unknown",
    );
    return jsonResponse({ ok: false, error: "Smart notification dispatch failed" }, 500);
  }
});
