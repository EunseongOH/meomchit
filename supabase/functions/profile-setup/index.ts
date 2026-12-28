// 첫 로그인: 약관 동의 기록과 닉네임 정하기(비우면 자동 부여). 개발 스펙 7.1, 기능 명세 7.1.
import { ApiError, handler, isUuid, sha256, sqlError } from "../_shared/http.ts";
import { GUARDIAN_ERRORS, GUARDIAN_VERSION } from "../_shared/guardian.ts";
import { appLang } from "../_shared/lang.ts";
import { checkNickname, ensureFree, generateNickname } from "../_shared/nickname.ts";

// 개인정보는 서비스 계약 이행에 필요한 만큼만 처리해서 동의 대신 알려요(개인정보 보호법 제15조 제1항 제4호).
// 앱은 안내를 보여 준 기록으로 privacy_notice를 보내요. 동의를 받는 건 나이 확인, 약관, 선택 항목뿐이에요.
type Consent = { item: string; version: string; agreed: boolean };
const ITEMS = ["age14", "age16", "terms", "privacy", "privacy_notice", "marketing"];

/** 아는 항목만 한 번씩 받아요. */
function readConsents(raw: unknown): Consent[] {
  if (!Array.isArray(raw)) return [];
  return ITEMS.flatMap((item) => {
    const c = raw.find((x) => x?.item === item);
    return c ? [{ item, version: String(c.version ?? "").slice(0, 40), agreed: c.agreed === true }] : [];
  });
}

Deno.serve(handler("profile-setup", async ({ userId, admin, body }) => {
  const consents = readConsents(body.consents);

  // 스스로 가입할 수 없는 나이면 나이 확인 대신 보호자가 동의한 부탁(id와 비밀 값)을 보내요.
  const guardian = body.guardian as { id?: unknown; secret?: unknown } | undefined;

  // 일본판은 만 16세부터 스스로 가입해요.
  const required = [appLang(body.lang) === "ja" ? "age16" : "age14", "terms"];
  for (const item of required) {
    if (guardian && item !== "terms") continue;
    if (!consents.some((c) => c.item === item && c.agreed)) {
      throw new ApiError("CONSENT_REQUIRED", 422, { item });
    }
  }
  // 닉네임을 비워 보내면 서버가 겹치지 않는 닉네임을 정해요.
  const given = String(body.nickname ?? "").trim();
  const nickname = given ? checkNickname(given) : await generateNickname(admin, body.lang);
  await ensureFree(admin, nickname, userId);

  if (guardian) {
    if (!isUuid(guardian.id)) throw new ApiError("GUARDIAN_REQUIRED", 409);
    const { error } = await admin.rpc("guardian_claim", {
      p_user: userId, p_id: guardian.id, p_secret_hash: await sha256(String(guardian.secret ?? "")),
    });
    sqlError(error, GUARDIAN_ERRORS);
  }

  // 보호자 동의로 가입한 계정은 이 함수를 다시 불러도 그대로 보호해요.
  const { data: before, error: beforeError } = await admin.from("profiles").select("under14").eq("id", userId).maybeSingle();
  if (beforeError) throw beforeError;
  const under14 = !!guardian || before?.under14 === true;

  // consents가 profiles를 참조해서 프로필을 먼저 만들어요.
  const { error: profileError } = await admin
    .from("profiles")
    .upsert({ id: userId, nickname, under14, lang: appLang(body.lang) });
  if (profileError?.code === "23505") throw new ApiError("NICKNAME_TAKEN", 409);
  if (profileError) throw profileError;

  // 만 14세 미만에게는 광고성 알림 동의를 받지 않아요.
  const rows = consents.filter((c) => !under14 || (c.item !== "marketing" && c.item !== "age14" && c.item !== "age16"))
    .map((c) => ({ user_id: userId, item: c.item, version: c.version, agreed: c.agreed }));
  if (guardian) rows.push({ user_id: userId, item: "guardian", version: GUARDIAN_VERSION, agreed: true });
  const { error: consentError } = await admin.from("consents").upsert(rows);
  if (consentError) throw consentError;

  const { data: entitlements } = await admin.rpc("entitlements_for", { p_user: userId });
  return { nickname, entitlements };
}));
