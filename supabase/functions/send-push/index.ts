// Supabase Edge Function: send-push
// Dispatches high-priority, data-only FCM HTTP v1 pushes with android.priority = "HIGH"
// and ttl = "60s" so Android wakes immediately from Doze and runs MorganFirebaseMessagingService.

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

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
      scope: "https://www.googleapis.com/auth/firebase.messaging",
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

serve(async (req: Request) => {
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
    const payload = (await req.json()) as PushRequestPayload;
    const rawTokens = [
      ...(Array.isArray(payload.tokens) ? payload.tokens : []),
      ...(payload.token ? [payload.token] : []),
    ]
      .map((t) => String(t ?? "").trim())
      .filter((t) => t.length > 0);
    const tokens = Array.from(new Set(rawTokens));

    if (tokens.length === 0) {
      return new Response(JSON.stringify({ ok: false, error: "No recipient tokens provided" }), {
        status: 400,
        headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
      });
    }

    const sa = loadServiceAccount();
    const accessToken = await getGoogleAccessToken(sa);
    const fcmEndpoint =
      `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;

    // Strictly data-only payload + Android HIGH priority + 60s TTL so Doze wakes immediately
    // and MorganFirebaseMessagingService can enforce ActiveChatTracker + SeenMessageTracker.
    const stringData = normalizeStringData(payload);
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
        const respText = await resp.text();
        return {
          tokenPrefix: token.slice(0, 14),
          ok: resp.ok,
          status: resp.status,
          response: respText.slice(0, 240),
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
    const message = err instanceof Error ? err.message : String(err);
    return new Response(JSON.stringify({ ok: false, error: message }), {
      status: 500,
      headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
    });
  }
});
