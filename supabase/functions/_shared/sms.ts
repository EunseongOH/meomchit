// 문자 보내기(솔라피). 보호자 동의를 확인했다고 알리는 데만 써요. 광고 문자는 보내지 않아요.
// https://solapi.com/developers/api/messages
import { ApiError } from "./http.ts";

const hex = (b: ArrayBuffer | Uint8Array) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");

/** 로컬 테스트에서만 문자를 보내지 않고 넘어가요. 실제 프로젝트(https 주소)에서는 값이 있어도 무시해요. */
const dryRun = () => Deno.env.get("SMS_DRY_RUN") === "1" && !(Deno.env.get("SUPABASE_URL") ?? "https:").startsWith("https:");

/** 비밀 값 세 개를 모두 넣어야 보호자 동의를 받을 수 있어요(docs/setup.md). */
export function smsReady(): boolean {
  return dryRun() || ["SOLAPI_API_KEY", "SOLAPI_API_SECRET", "SOLAPI_SENDER"].every((k) => !!Deno.env.get(k));
}

export async function sendSms(to: string, subject: string, text: string): Promise<void> {
  if (dryRun()) return;
  const date = new Date().toISOString();
  const salt = hex(crypto.getRandomValues(new Uint8Array(16)));
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(Deno.env.get("SOLAPI_API_SECRET")!),
    { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const signature = hex(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(date + salt)));
  try {
    const r = await fetch("https://api.solapi.com/messages/v4/send-many/detail", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        authorization: `HMAC-SHA256 apiKey=${Deno.env.get("SOLAPI_API_KEY")}, date=${date}, salt=${salt}, signature=${signature}`,
      },
      body: JSON.stringify({ messages: [{ to, from: Deno.env.get("SOLAPI_SENDER"), subject, text }] }),
      signal: AbortSignal.timeout(10_000),
    });
    const res = await r.json().catch(() => ({}));
    if (r.ok && !(res.failedMessageList?.length)) return;
    // 번호와 문구는 기록에 남기지 않아요.
    console.error("sms", r.status, res.errorCode ?? res.failedMessageList?.[0]?.statusCode ?? "unknown");
  } catch (e) {
    console.error("sms", e instanceof Error ? e.name : "unknown");
  }
  throw new ApiError("SMS_FAILED", 502);
}
