// 메일 보내기와 받기(Resend 무료 요금제). 보호자 동의에만 써요. 광고 메일은 보내지 않아요.
// https://resend.com/docs/api-reference/emails/send-email , https://resend.com/docs/webhooks/emails/received
import { ApiError } from "./http.ts";

/** 로컬 테스트에서만 메일을 실제로 주고받지 않아요. 실제 프로젝트(https 주소)에서는 값이 있어도 무시해요. */
export const mailDryRun = () => Deno.env.get("MAIL_DRY_RUN") === "1" && !(Deno.env.get("SUPABASE_URL") ?? "https:").startsWith("https:");

/** 비밀 값 세 개를 모두 넣어야 보호자 동의를 받을 수 있어요(docs/setup.md). */
export function mailReady(): boolean {
  return mailDryRun() || ["RESEND_API_KEY", "RESEND_WEBHOOK_SECRET", "GUARDIAN_MAIL_DOMAIN"].every((k) => !!Deno.env.get(k));
}

export const mailDomain = () => Deno.env.get("GUARDIAN_MAIL_DOMAIN") ?? "mail.example.com";

export type Mail = { subject: string; text: string; html: string };

/** key가 같으면 다시 불러도 한 번만 보내요(하루 동안). */
export async function sendMail(to: string, mail: Mail, opts: { replyTo?: string; key: string }): Promise<void> {
  if (mailDryRun()) return;
  let code = "unknown";
  try {
    const r = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${Deno.env.get("RESEND_API_KEY")}`, "idempotency-key": opts.key },
      body: JSON.stringify({ from: `멈칫 <hello@${mailDomain()}>`, to: [to], reply_to: opts.replyTo, ...mail }),
      signal: AbortSignal.timeout(10_000),
    });
    if (r.ok) return;
    code = (await r.json().catch(() => ({}))).name ?? code;
    // 주소와 내용은 기록에 남기지 않아요.
    console.error("mail", r.status, code);
  } catch (e) {
    console.error("mail", e instanceof Error ? e.name : "unknown");
  }
  // 무료로 보낼 수 있는 하루나 한 달 횟수를 다 썼어요.
  if (code === "daily_quota_exceeded" || code === "monthly_quota_exceeded") throw new ApiError("MAIL_BUSY", 503);
  throw new ApiError("MAIL_FAILED", 502);
}

export type Received = { text: string; headers: Record<string, string> };

/** 받은 메일의 본문. 웹훅에는 본문이 없어서 따로 읽어요. */
export async function readMail(id: string): Promise<Received> {
  const r = await fetch(`https://api.resend.com/emails/receiving/${encodeURIComponent(id)}`, {
    headers: { authorization: `Bearer ${Deno.env.get("RESEND_API_KEY")}` },
    signal: AbortSignal.timeout(10_000),
  });
  if (!r.ok) throw new Error(`read mail ${r.status}`);
  const d = await r.json();
  const headers = Object.fromEntries(Object.entries(d.headers ?? {}).map(([k, v]) => [k.toLowerCase(), String(v)]));
  return { text: d.text || htmlToText(d.html ?? ""), headers };
}

export const htmlToText = (html: string) =>
  html.replace(/<(style|script|head)\b[\s\S]*?<\/\1>/gi, "").replace(/<br\s*\/?>|<\/(p|div|tr|li|h\d)>/gi, "\n").replace(/<[^>]*>/g, "")
    .replace(/&nbsp;/g, " ").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&amp;/g, "&");

/** 웹훅 서명 확인(Svix 방식). 5분이 지난 요청은 받지 않아요. */
export async function verifyWebhook(headers: Headers, raw: string, secret: string, now = Date.now()): Promise<boolean> {
  const id = headers.get("svix-id"), at = headers.get("svix-timestamp"), sent = headers.get("svix-signature");
  if (!secret || !id || !at || !sent || !(Math.abs(now / 1000 - Number(at)) < 300)) return false;
  const bytes = (b64: string) => Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("raw", bytes(secret.replace(/^whsec_/, "")), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  const signed = new TextEncoder().encode(`${id}.${at}.${raw}`);
  for (const s of sent.split(" ")) {
    const [version, value] = s.split(",");
    if (version !== "v1" || !value) continue;
    try {
      if (await crypto.subtle.verify("HMAC", key, bytes(value), signed)) return true;
    } catch { /* base64가 아닌 값 */ }
  }
  return false;
}
