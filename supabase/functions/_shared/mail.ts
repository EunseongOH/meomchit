// 메일 보내기(Resend 무료 요금제). 보호자 동의에만 써요. 광고 메일은 보내지 않아요.
// https://resend.com/docs/api-reference/emails/send-email
import { ApiError } from "./http.ts";

/** 로컬 테스트에서만 메일을 실제로 보내지 않아요. 실제 프로젝트(https 주소)에서는 값이 있어도 무시해요. */
const dryRun = () => Deno.env.get("MAIL_DRY_RUN") === "1" && !(Deno.env.get("SUPABASE_URL") ?? "https:").startsWith("https:");

/** 비밀 값 두 개를 모두 넣어야 보호자 동의를 받을 수 있어요(docs/setup.md). */
export function mailReady(): boolean {
  return dryRun() || ["RESEND_API_KEY", "GUARDIAN_MAIL_DOMAIN"].every((k) => !!Deno.env.get(k));
}

export type Mail = { subject: string; text: string; html: string };

export async function sendMail(to: string, mail: Mail): Promise<void> {
  if (dryRun()) return;
  let code = "unknown";
  try {
    const r = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${Deno.env.get("RESEND_API_KEY")}` },
      body: JSON.stringify({ from: `멈칫 <hello@${Deno.env.get("GUARDIAN_MAIL_DOMAIN")}>`, to: [to], ...mail }),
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
