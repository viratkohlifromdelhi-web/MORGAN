// Supabase Edge Function: send-push
// Dispatches high-priority, data-only FCM HTTP v1 pushes with android.priority = "HIGH"
// and ttl = "60s" so Android wakes immediately from Doze and runs MorganFirebaseMessagingService.

import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.10.0";

const keys = createRemoteJWKSet(new URL(
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"
));
const denied = (status = 403) => new Response("Not authorized", { status, headers: CORS_HEADERS });
const validId = (id: unknown): id is string =>
  typeof id === "string" && /^[A-Za-z0-9_-]{1,256}$/.test(id);

type Field = { stringValue?: string; integerValue?: string; booleanValue?: boolean; timestampValue?: string; arrayValue?: { values?: Field[] } };
type Fields = Record<string, Field>;
function strings(field?: Field) {
  return (field?.arrayValue?.values ?? []).map(v => v.stringValue ?? "");
}


const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type, x-firebase-token",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

interface PushRequestPayload {
  action?: string;
  recipientUids?: string[];
  tokens?: string[];
  token?: string;
  title?: string;
  body?: string;
  data?: Record<string, unknown>;
  priority?: string;
  ttl?: string;
  android?: {
    priority?: string;
    ttl?: string;
  };
}

let cachedAccessToken: { token: string; expiresAtMs: number } | null = null;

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

  const projectId = Deno.env.get("FIREBASE_PROJECT_ID") ?? "gen-lang-client-0754090753";
  const clientEmail = Deno.env.get("FIREBASE_CLIENT_EMAIL") ?? "";
  const privateKey = Deno.env.get("FIREBASE_PRIVATE_KEY") ?? "";
  if (!clientEmail || !privateKey) {
    throw new Error(
      "Missing Firebase service account credentials (set FIREBASE_SERVICE_ACCOUNT_JSON or FIREBASE_CLIENT_EMAIL + FIREBASE_PRIVATE_KEY).",
    );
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
      scope: "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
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
    const errText = await tokenResp.text();
    throw new Error(`OAuth2 token exchange failed (${tokenResp.status}): ${errText}`);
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

const FIRESTORE_DATABASE_ID = "ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81";
const SUPER_ADMIN_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2";
const FIRESTORE_API = "https://firestore.googleapis.com/v1/projects/";

function firestoreDatabase(sa: ServiceAccount) {
  return Deno.env.get("FIRESTORE_DATABASE_ID") ?? FIRESTORE_DATABASE_ID;
}

function fsString(fields: Fields, key: string): string {
  return fields[key]?.stringValue ?? "";
}

function fsInt(fields: Fields, key: string): number {
  return Number(fields[key]?.integerValue ?? 0);
}

function fsBool(fields: Fields, key: string): boolean {
  return fields[key]?.booleanValue === true;
}

async function firestoreGet(sa: ServiceAccount, accessToken: string, path: string) {
  const response = await fetch(`${FIRESTORE_API}${sa.project_id}/databases/${encodeURIComponent(firestoreDatabase(sa))}/documents/${path}`, {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`Firestore read failed (${response.status})`);
  return await response.json() as { fields?: Fields; updateTime?: string };
}

async function firestorePatch(sa: ServiceAccount, accessToken: string, path: string, fields: Record<string, unknown>, mask: string[]) {
  const query = mask.map(k => `updateMask.fieldPaths=${encodeURIComponent(k)}`).join("&");
  const body = { fields: Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, typeof value === "number"
    ? { integerValue: String(value) }
    : { timestampValue: new Date(String(value)).toISOString() }])) };
  const response = await fetch(`${FIRESTORE_API}${sa.project_id}/databases/${encodeURIComponent(firestoreDatabase(sa))}/documents/${path}?${query}`, {
    method: "PATCH",
    headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`Firestore update failed (${response.status})`);
}

async function broadcastApprovedUpdate(sa: ServiceAccount, uid: string, requestedData: Record<string, string>) {
  if (uid !== (Deno.env.get("FIREBASE_SUPER_ADMIN_UID") ?? SUPER_ADMIN_UID) ||
      requestedData.senderId !== uid || requestedData.type !== "app_update") return denied();
  const versionCode = Number(requestedData.versionCode);
  if (!Number.isSafeInteger(versionCode) || versionCode < 1) return denied(400);

  const accessToken = await getGoogleAccessToken(sa);
  const gateDoc = await firestoreGet(sa, accessToken, "app_config/release_gate");
  const gate = gateDoc?.fields ?? {};
  const approvedVersionCode = fsInt(gate, "approvedVersionCode");
  if (!gateDoc || approvedVersionCode !== versionCode || fsString(gate, "approvedBy") !== uid ||
      fsString(gate, "downloadPageUrl").length === 0 || fsString(gate, "apkUrl").length === 0) return denied();
  if (fsInt(gate, "broadcastedVersionCode") >= approvedVersionCode) {
    return new Response(JSON.stringify({ ok: true, delivered: 0, failed: 0, alreadyBroadcast: true }), {
      status: 200, headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
    });
  }

  const base = `${FIRESTORE_API}${sa.project_id}/databases/${encodeURIComponent(firestoreDatabase(sa))}/documents/users`;
  let pageToken = "";
  const tokens = new Set<string>();
  do {
    const url = new URL(base);
    url.searchParams.set("pageSize", "1000");
    if (pageToken) url.searchParams.set("pageToken", pageToken);
    const response = await fetch(url, { headers: { Authorization: `Bearer ${accessToken}` } });
    if (!response.ok) throw new Error(`Firestore user listing failed (${response.status})`);
    const page = await response.json();
    for (const doc of page.documents ?? []) {
      const fields = (doc.fields ?? {}) as Fields;
      for (const token of [...strings(fields.fcmTokens), fsString(fields, "fcmToken")]) {
        if (token.length > 0) tokens.add(token);
      }
      if (tokens.size > 50000) throw new Error("Broadcast recipient limit exceeded");
    }
    pageToken = page.nextPageToken ?? "";
  } while (pageToken);
  if (!tokens.size) return denied();

  const title = `Morgan v${fsString(gate, "approvedVersionName")} is out!`;
  const body = "Tap to download the latest update with new features & fixes.";
  const sentAtMs = String(Date.now());
  const data: Record<string, string> = {
    type: "app_update",
    senderId: uid,
    versionCode: String(approvedVersionCode),
    versionName: fsString(gate, "approvedVersionName"),
    apkUrl: fsString(gate, "apkUrl"),
    downloadPageUrl: fsString(gate, "downloadPageUrl"),
    isMandatory: String(fsBool(gate, "isMandatory")),
    approvedAt: String(fsInt(gate, "approvedAt")),
    title,
    body,
    preview: body,
    sentAtMs,
    timestamp: sentAtMs,
    priority: "high",
    dataOnly: "true",
  };
  const fcmEndpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const tokenList = [...tokens];
  const results: { ok: boolean; status: number }[] = [];
  for (let offset = 0; offset < tokenList.length; offset += 100) {
    const batch = tokenList.slice(offset, offset + 100);
    const batchResults = await Promise.all(batch.map(async token => {
      const resp = await fetch(fcmEndpoint, {
        method: "POST",
        headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json; charset=UTF-8" },
        body: JSON.stringify({ message: { token, data, android: { priority: "HIGH", ttl: "60s" } } }),
      });
      await resp.body?.cancel();
      return { ok: resp.ok, status: resp.status };
    }));
    results.push(...batchResults);
  }
  const delivered = results.filter(result => result.ok).length;
  const failed = results.length - delivered;
  if (delivered > 0) {
    await firestorePatch(sa, accessToken, "app_config/release_gate", {
      broadcastedVersionCode: approvedVersionCode,
      broadcastedAt: new Date().toISOString(),
    }, ["broadcastedVersionCode", "broadcastedAt"]);
  }
  return new Response(JSON.stringify({ ok: delivered > 0, delivered, failed, androidPriority: "HIGH", ttl: "60s", results }), {
    status: delivered > 0 ? 200 : 502,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
  });
}

function normalizeStringData(payload: PushRequestPayload): Record<string, string> {
  const out: Record<string, string> = {};
  const raw = payload.data ?? {};
  for (const [k, v] of Object.entries(raw)) {
    out[k] = v === null || v === undefined ? "" : String(v);
  }
  if (!out.body && payload.body) {
    out.body = String(payload.body);
  }
  if (!out.preview && out.body) {
    out.preview = out.body;
  }
  if (!out.title && payload.title) {
    out.title = String(payload.title);
  }
  if (!out.sentAtMs) {
    out.sentAtMs = out.timestamp && /^\d+$/.test(out.timestamp)
      ? out.timestamp
      : String(Date.now());
  }
  if (!out.timestamp) {
    out.timestamp = out.sentAtMs;
  }
  out.priority = "high";
  out.dataOnly = "true";
  return out;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
    });
  }

  try {
    const idToken = req.headers.get("x-firebase-token");
    if (!idToken) return denied(401);
    const sa = loadServiceAccount();
    const verified = await jwtVerify(idToken, keys, {
      algorithms: ["RS256"], audience: sa.project_id,
      issuer: "https://securetoken.google.com/" + sa.project_id,
      requiredClaims: ["sub", "exp", "iat"],
    }).catch(() => null);
    const uid = verified?.payload.sub;
    if (!validId(uid)) return denied(401);
    const payload = (await req.json()) as PushRequestPayload;
    const data = normalizeStringData(payload);
    if (payload.action === "broadcast_approved_update") {
      return await broadcastApprovedUpdate(sa, uid, data);
    }
    if (data.senderId !== uid || !Array.isArray(payload.recipientUids)) return denied();
    const recipients = [...new Set(payload.recipientUids)];
    if (!recipients.length || recipients.length > 100 || !recipients.every(validId)) return denied(400);

    // Read through Firestore as the caller, never with elevated service-account access.
    const db = Deno.env.get("FIRESTORE_DATABASE_ID") ?? "ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81";
    const read = async (path: string): Promise<Fields | null> => {
      const response = await fetch("https://firestore.googleapis.com/v1/projects/" + sa.project_id +
        "/databases/" + encodeURIComponent(db) + "/documents/" + path, {
          headers: { Authorization: "Bearer " + idToken },
        });
      if (!response.ok) { await response.body?.cancel(); return null; }
      return (await response.json()).fields ?? {};
    };
    if (data.isTest === "true") {
      if (recipients.length !== 1 || recipients[0] !== uid) return denied();
    } else if (data.type === "chat_message") {
      if (!validId(data.chatId) || !validId(data.messageId)) return denied();
      const path = "chats/" + data.chatId;
      const [chat, message] = await Promise.all([read(path), read(path + "/messages/" + data.messageId)]);
      const members = strings(chat?.participantIds);
      if (!members.includes(uid) || message?.senderId?.stringValue !== uid ||
          recipients.some(id => !members.includes(id))) return denied();
    } else if (data.type === "new_follower") {
      if (recipients.length !== 1 || !await read("users/" + uid + "/following/" + recipients[0])) return denied();
    } else if (data.type === "chat_request" || data.type === "chat_request_accepted") {
      if (recipients.length !== 1) return denied();
      const pair = await read("chat_requests/" + [uid, recipients[0]].sort().join("_"));
      const pending = data.type === "chat_request";
      if (pair?.status?.stringValue !== (pending ? "pending" : "accepted") ||
          pair?.fromUid?.stringValue !== (pending ? uid : recipients[0]) ||
          pair?.toUid?.stringValue !== (pending ? recipients[0] : uid)) return denied();
    } else if (data.type === "game_invite") {
      if (!validId(data.roomCode) || !["dots","snakes","ludo","chess"].includes(data.gameType)) return denied();
      const root = Deno.env.get("FIREBASE_DATABASE_URL")?.replace(/\/$/, "");
      if (!root?.startsWith("https://")) return denied();
      const lookup = await fetch(root + "/" + data.gameType + "Rooms/" + data.roomCode +
        "/players/" + uid + ".json?auth=" + encodeURIComponent(idToken), { redirect: "error" });
      if (!lookup.ok || !(await lookup.json())) return denied();
    } else return denied();

    const sender = await read("users/" + uid);
    if (!sender) return denied();
    const blocked = strings(sender.blockedUids);
    const requested = new Set([...(payload.tokens ?? []), payload.token ?? ""]);
    const devices = await Promise.all(recipients.map(async recipient => {
      if (blocked.includes(recipient)) return [];
      const user = await read("users/" + recipient);
      if (!user || strings(user.blockedUids).includes(uid)) return [];
      return [...strings(user.fcmTokens), user.fcmToken?.stringValue ?? ""]
        .filter(token => token.length > 0 && requested.has(token));
    }));
    const tokens = [...new Set(devices.flat())];
    if (!tokens.length || tokens.length > 500) return denied();
    const accessToken = await getGoogleAccessToken(sa);
    const fcmEndpoint =
      `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;

    // Strictly data-only payload + Android HIGH priority + 60s TTL so Doze wakes immediately
    // and MorganFirebaseMessagingService can enforce ActiveChatTracker + SeenMessageTracker.
    const stringData = data;
    const ttl = (payload.android?.ttl ?? payload.ttl ?? "60s").trim() || "60s";

    const results = await Promise.all(
      tokens.map(async (token) => {
        const fcmBody = {
          message: {
            token,
            data: stringData,
            android: {
              priority: "HIGH",
              ttl,
            },
          },
        };
        const resp = await fetch(fcmEndpoint, {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${accessToken}`,
            "Content-Type": "application/json; charset=UTF-8",
          },
          body: JSON.stringify(fcmBody),
        });
        await resp.body?.cancel();
        return {

          ok: resp.ok,
          status: resp.status,

        };
      }),
    );

    const delivered = results.filter((r) => r.ok).length;
    const failed = results.length - delivered;

    return new Response(
      JSON.stringify({
        ok: delivered > 0,
        delivered,
        failed,
        androidPriority: "HIGH",
        ttl,
        results,
      }),
      {
        status: delivered > 0 ? 200 : 502,
        headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
      },
    );
  } catch (err) {
    const message = "Push dispatch failed";
    return new Response(JSON.stringify({ ok: false, error: message }), {
      status: 500,
      headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
    });
  }
});
