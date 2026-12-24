// 보호자 동의 함수들이 같이 써요: 링크, 입력 검사, 동의 메일 보내기.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { ApiError, sqlError } from "./http.ts";
import { consentMail } from "./guardian_mails.ts";
import { mailDomain, mailReady, sendMail } from "./mail.ts";

/** 보호자에게 보여준 안내문 버전. 동의 화면과 메일의 내용이 바뀌면 올려요. */
export const GUARDIAN_VERSION = "2026-12-25";

export const GUARDIAN_ERRORS: Record<string, number> = {
  GUARDIAN_REQUIRED: 409,
  GUARDIAN_CANNOT_ASK: 409,
  GUARDIAN_CLOSED: 410,
  MAIL_LIMIT: 429,
  REQUEST_COOLDOWN: 429,
};

/** 보호자 페이지 주소. 초대 링크와 같은 도메인을 써요. */
export const guardianUrl = (path: string) => new URL(`/g/${path}`, Deno.env.get("INVITE_BASE_URL") ?? "https://meomchit.sortify.kr/i/").href;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (v: unknown): v is string => typeof v === "string" && UUID.test(v);

const hex = (b: ArrayBuffer | Uint8Array) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
export const newToken = () => hex(crypto.getRandomValues(new Uint8Array(16)));
export const sha256 = async (s: string) => hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
/** 이메일과 접속 주소는 횟수만 세면 돼서, 되돌릴 수 없는 값으로 바꿔 둬요. */
export const peppered = (s: string) => sha256(`${Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")}:${s}`);

/** 메일을 주고받을 수 없으면 동의도 끝낼 수 없어서, 부탁부터 받지 않아요. */
export function requireReady() {
  if (!mailReady()) throw new ApiError("GUARDIAN_NOT_READY", 503);
}

/** 보호자가 답장하는 주소. 메일마다 달라서 누구의 답장인지 이 주소로 알아요. */
export const replyAddress = (token: string) => `agree-${token}@${mailDomain()}`;
export const replyToken = (to: string) => to.toLowerCase().match(/\bagree-([0-9a-f]{32})@/)?.[1];

const EMAIL = /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}$/i;

/**
 * 보호자의 답. 동의하지 않으면 바로 저장하고, 동의하려면 동의 내용을 메일로 보내요. 동의는 답장이 와야 끝나요(guardian-inbound).
 * resend면 방금 보낸 곳으로 다시 보내요.
 */
export async function answer(admin: SupabaseClient, id: string, by: string | null, body: Record<string, unknown>) {
  if (body.agree !== true) {
    const { error } = await admin.rpc("guardian_refuse", { p_id: id, p_by: by });
    sqlError(error, GUARDIAN_ERRORS);
    return { status: "refused" };
  }
  requireReady();
  let name = String(body.name ?? "").trim();
  let email = String(body.email ?? "").trim().toLowerCase();
  if (body.resend === true) {
    const { data, error } = await admin.from("guardian_mails").select("guardian_name, guardian_email").eq("request_id", id).maybeSingle();
    if (error) throw error;
    if (!data) throw new ApiError("GUARDIAN_CLOSED", 410);
    name = data.guardian_name;
    email = data.guardian_email;
  }
  if (!/^[가-힣a-zA-Z ]{2,20}$/.test(name)) throw new ApiError("BAD_REQUEST", 400, { field: "name" });
  if (email.length > 254 || !EMAIL.test(email)) throw new ApiError("BAD_REQUEST", 400, { field: "email" });

  const { data: mail, error } = await admin.rpc("guardian_mail_start", {
    p_id: id, p_by: by, p_name: name, p_email: email, p_hash: await peppered(email), p_version: GUARDIAN_VERSION, p_token: newToken(),
  });
  sqlError(error, GUARDIAN_ERRORS);
  const reply = replyAddress(mail.reply_token);
  try {
    await sendMail(email, consentMail(name, reply, mail.expires_at), { replyTo: reply, key: `ask-${newToken()}` });
  } catch (e) {
    await admin.rpc("guardian_mail_done", { p_id: id, p_ok: false });
    throw e;
  }
  const { data: hint, error: doneError } = await admin.rpc("guardian_mail_done", { p_id: id, p_ok: true });
  if (doneError) throw doneError;
  return { status: "pending", mail_hint: hint };
}
