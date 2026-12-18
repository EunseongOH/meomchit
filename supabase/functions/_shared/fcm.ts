// FCM HTTP v1 보내기. 서비스 계정 키(JSON)는 Supabase 비밀 값 FCM_SERVICE_ACCOUNT에만 둬요. 개발 스펙 8.3.

type ServiceAccount = { client_email: string; private_key: string; project_id: string };

let cached: { token: string; until: number } | null = null;

const b64url = (data: Uint8Array | string) => {
  const bytes = typeof data === "string" ? new TextEncoder().encode(data) : data;
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};

async function accessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cached && cached.until > now + 60) return cached.token;
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${claims}`)));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${header}.${claims}.${b64url(sig)}`,
    }),
  });
  if (!res.ok) throw new Error(`token ${res.status}`);
  const json = await res.json() as { access_token: string; expires_in: number };
  cached = { token: json.access_token, until: now + json.expires_in };
  return json.access_token;
}

/** 데이터 메시지만 보내요. 문구는 앱이 닉네임과 님 규칙에 맞춰 만들어요. 실패한 토큰 목록을 돌려줘요. */
export async function sendData(tokens: string[], data: Record<string, string>): Promise<{ ok: boolean; dead: string[] }> {
  const raw = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!raw) return { ok: false, dead: [] };
  const sa = JSON.parse(raw) as ServiceAccount;
  const token = await accessToken(sa);
  let ok = tokens.length === 0;
  const dead: string[] = [];
  for (const t of tokens) {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
      body: JSON.stringify({ message: { token: t, data, android: { priority: "high" } } }),
    });
    if (res.ok) ok = true;
    else if (res.status === 404 || res.status === 400) dead.push(t);
  }
  return { ok, dead };
}
