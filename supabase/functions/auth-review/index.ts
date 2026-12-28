// 앱 심사자 전용 로그인. 구글이 심사할 때 소셜 계정의 본인 확인 없이 모든 기능을 볼 수 있게 해요.
// 비밀 값 REVIEW_LOGIN_ID, REVIEW_LOGIN_PASSWORD가 맞으면 정해진 계정 하나의 세션만 돌려줘요.
// 두 값을 지우면 바로 꺼져요. 권한은 일반 이용자와 같고, 유료 기능만 결제 없이 열어 둬요.
import { ApiError, clientIp, peppered, publicHandler, rateLimit } from "../_shared/http.ts";
import { generateNickname } from "../_shared/nickname.ts";
import { checkReviewLogin } from "../_shared/review.ts";

const EMAIL = "app-review@users.invalid";

Deno.serve(publicHandler("auth-review", async (admin, body, req) => {
  await rateLimit(admin, `auth-review:${await peppered(clientIp(req))}`, [10, 60]);
  await checkReviewLogin(
    { id: body.id, password: body.password },
    { id: Deno.env.get("REVIEW_LOGIN_ID"), password: Deno.env.get("REVIEW_LOGIN_PASSWORD") },
  );

  // 이미 있으면 오류가 나요. 정말 우리가 만든 계정인지는 아래에서 표시(app_metadata)로 확인해요.
  const { error: createError } = await admin.auth.admin.createUser({
    email: EMAIL, email_confirm: true, app_metadata: { app_review: true },
  });
  if (createError && createError.code !== "email_exists") throw createError;

  const { data: generated, error: linkError } = await admin.auth.admin.generateLink({ type: "magiclink", email: EMAIL });
  if (linkError || !generated.properties?.hashed_token) throw linkError ?? new Error("generate link failed");
  if (generated.user.app_metadata?.app_review !== true) throw new ApiError("REVIEW_LOGIN_INVALID", 401);
  const userId = generated.user.id;

  const { data: profile, error: readError } = await admin.from("profiles").select("id").eq("id", userId).maybeSingle();
  if (readError) throw readError;
  if (!profile) {
    const { error } = await admin.from("profiles").insert({ id: userId, nickname: await generateNickname(admin, "en"), lang: "en" });
    if (error) throw error;
  }
  const { data: features, error: featureError } = await admin.from("features").select("key");
  if (featureError) throw featureError;
  const { error: overrideError } = await admin.from("user_overrides").upsert(
    features.map((f) => ({ user_id: userId, feature_key: f.key, enabled: true, limit_value: -1, reason: "app review" })),
  );
  if (overrideError) throw overrideError;

  const { data: verified, error: verifyError } = await admin.auth.verifyOtp({
    type: "magiclink", token_hash: generated.properties.hashed_token,
  });
  if (verifyError || !verified.session) throw verifyError ?? new Error("verify failed");
  const s = verified.session;
  return { access_token: s.access_token, refresh_token: s.refresh_token, expires_in: s.expires_in };
}));
