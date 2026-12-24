// 보호자 동의 함수들이 같이 써요: 링크, 입력 검사, 답 저장과 확인 문자.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { ApiError, sqlError } from "./http.ts";
import { sendSms, smsReady } from "./sms.ts";

/** 보호자에게 보여준 안내문 버전. 동의 화면의 내용이 바뀌면 올려요. */
export const GUARDIAN_VERSION = "2026-12-25";

export const GUARDIAN_ERRORS: Record<string, number> = {
  GUARDIAN_REQUIRED: 409,
  GUARDIAN_CANNOT_ASK: 409,
  GUARDIAN_CLOSED: 410,
  SMS_LIMIT: 429,
  REQUEST_COOLDOWN: 429,
};

/** 보호자 페이지 주소. 초대 링크와 같은 도메인을 써요. */
export const guardianUrl = (path: string) => new URL(`/g/${path}`, Deno.env.get("INVITE_BASE_URL") ?? "https://meomchit.sortify.kr/i/").href;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (v: unknown): v is string => typeof v === "string" && UUID.test(v);

const hex = (b: ArrayBuffer | Uint8Array) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
export const newToken = () => hex(crypto.getRandomValues(new Uint8Array(16)));
export const sha256 = async (s: string) => hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
/** 번호와 접속 주소는 횟수만 세면 돼서, 되돌릴 수 없는 값으로 바꿔 둬요. */
export const peppered = (s: string) => sha256(`${Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")}:${s}`);

/** 문자를 보낼 수 없으면 동의도 끝낼 수 없어서, 부탁부터 받지 않아요. */
export function requireReady() {
  if (!smsReady()) throw new ApiError("GUARDIAN_NOT_READY", 503);
}

/** 보호자의 답을 저장하고, 동의했으면 확인 문자를 보내요. 문자를 못 보내면 동의도 되돌려요. */
export async function saveAnswer(admin: SupabaseClient, id: string, by: string | null, body: Record<string, unknown>) {
  const agree = body.agree === true;
  const name = String(body.name ?? "").trim();
  const phone = String(body.phone ?? "").replace(/[^0-9]/g, "");
  if (agree) {
    requireReady();
    if (!/^[가-힣a-zA-Z ]{2,20}$/.test(name)) throw new ApiError("BAD_REQUEST", 400, { field: "name" });
    if (!/^01[016789][0-9]{7,8}$/.test(phone)) throw new ApiError("BAD_REQUEST", 400, { field: "phone" });
  }
  const token = newToken();
  const { error } = await admin.rpc("guardian_answer", {
    p_id: id, p_by: by, p_agree: agree, p_name: name, p_phone: phone, p_phone_hash: await peppered(phone),
    p_version: GUARDIAN_VERSION, p_token: token,
  });
  sqlError(error, GUARDIAN_ERRORS);
  if (!agree) return { status: "refused" };
  try {
    await sendSms(phone, "멈칫 가입 동의 안내", consentText(name, guardianUrl(`m/${token}`)));
  } catch (e) {
    await admin.rpc("guardian_undo", { p_id: id });
    throw e;
  }
  return { status: "agreed" };
}

const consentText = (name: string, url: string) =>
  `[멈칫] ${name}님, 자녀의 멈칫 가입에 동의해 주셔서 고마워요.

멈칫은 휴대폰을 덜 쓰는 습관을 돕는 앱이에요. 동의한 내용은 아래에서 언제든 다시 보거나 취소할 수 있어요. 취소하면 자녀의 계정과 기록을 바로 지워요.

동의한 적이 없다면 아래에서 취소해 주세요.
동의 내용 보기, 취소하기
${url}`;
