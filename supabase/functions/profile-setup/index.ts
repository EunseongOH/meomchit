// 첫 로그인: 약관 동의 기록과 닉네임 정하기(비우면 자동 부여). 개발 스펙 7.1, 기능 명세 7.1.
import { ApiError, handler } from "../_shared/http.ts";
import { checkNickname, ensureFree, generateNickname } from "../_shared/nickname.ts";

const REQUIRED = ["age14", "terms", "privacy"] as const;

type Consent = { item: string; version: string; agreed: boolean };

Deno.serve(handler("profile-setup", async ({ userId, admin, body }) => {
  const consents = (body.consents ?? []) as Consent[];

  for (const item of REQUIRED) {
    if (!consents.some((c) => c.item === item && c.agreed)) {
      throw new ApiError("CONSENT_REQUIRED", 422, { item });
    }
  }
  // 닉네임을 비워 보내면 서버가 겹치지 않는 닉네임을 정해요.
  const given = String(body.nickname ?? "").trim();
  const nickname = given ? checkNickname(given) : await generateNickname(admin);
  await ensureFree(admin, nickname, userId);

  // consents가 profiles를 참조해서 프로필을 먼저 만들어요.
  const { error: profileError } = await admin
    .from("profiles")
    .upsert({ id: userId, nickname });
  if (profileError?.code === "23505") throw new ApiError("NICKNAME_TAKEN", 409);
  if (profileError) throw profileError;

  const { error: consentError } = await admin.from("consents").upsert(
    consents.map((c) => ({ user_id: userId, item: c.item, version: c.version, agreed: c.agreed })),
  );
  if (consentError) throw consentError;

  const { data: entitlements } = await admin.rpc("entitlements_for", { p_user: userId });
  return { nickname, entitlements };
}));
