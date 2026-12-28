// 네이버 로그인(개발 스펙 8.1의 2안). 앱이 받은 네이버 access token으로 프로필을 확인하고,
// Supabase 사용자를 찾거나 만들어 세션을 돌려줘요. 1안(커스텀 OAuth 공급자)이 되면 이 함수는 지워요.
// 사용자는 네이버 고유 id로 구분하고, 이메일로 다른 공급자 계정과 합치지 않아요.
import { ApiError, clientIp, peppered, publicHandler, rateLimit } from "../_shared/http.ts";

type NaverMe = { resultcode: string; response?: { id: string } };

/** 네이버는 이메일을 꼭 주지 않아서, 로그인 링크를 만들 때만 쓰는 주소를 만들어요. 메일은 보내지 않아요. */
const syntheticEmail = (naverId: string) => `naver_${naverId}@users.invalid`;

Deno.serve(publicHandler("auth-naver", async (admin, body, req) => {
  await rateLimit(admin, `auth-naver:${await peppered(clientIp(req))}`, [60, 60]);
  const accessToken = String(body.access_token ?? "");
  if (!accessToken) throw new ApiError("NAVER_TOKEN_INVALID", 401);

  const res = await fetch("https://openapi.naver.com/v1/nid/me", { headers: { authorization: `Bearer ${accessToken}` } });
  const me = (await res.json().catch(() => null)) as NaverMe | null;
  const naverId = me?.response?.id;
  if (!res.ok || me?.resultcode !== "00" || !naverId) throw new ApiError("NAVER_TOKEN_INVALID", 401);

  let email = syntheticEmail(naverId);
  const { data: link } = await admin.from("naver_identities").select("user_id").eq("naver_id", naverId).maybeSingle();
  let userId = link?.user_id as string | undefined;
  if (userId) {
    const { data: found, error } = await admin.auth.admin.getUserById(userId);
    if (error || !found.user.email) throw error ?? new Error("no email");
    email = found.user.email;
  } else {
    const { data: created, error } = await admin.auth.admin.createUser({
      email,
      email_confirm: true,
      app_metadata: { provider: "naver", providers: ["naver"] },
    });
    if (error || !created.user) throw error ?? new Error("create user failed");
    const { error: linkError } = await admin.from("naver_identities").insert({ naver_id: naverId, user_id: created.user.id });
    if (linkError) throw linkError;
    userId = created.user.id;
  }

  // 서버에서 세션을 만드는 공식 경로: 로그인 링크를 만들고 바로 그 토큰으로 확인해요.
  const { data: generated, error: linkErr } = await admin.auth.admin.generateLink({ type: "magiclink", email });
  if (linkErr || !generated.properties?.hashed_token) throw linkErr ?? new Error("generate link failed");
  const { data: verified, error: verifyErr } = await admin.auth.verifyOtp({
    type: "magiclink",
    token_hash: generated.properties.hashed_token,
  });
  if (verifyErr || !verified.session) throw verifyErr ?? new Error("verify failed");
  const s = verified.session;
  // 네이버 계정에 이어 둔 사용자가 아니면 세션을 주지 않아요.
  if (s.user.id !== userId) throw new Error("user mismatch");
  return { access_token: s.access_token, refresh_token: s.refresh_token, expires_in: s.expires_in, user_id: s.user.id };
}));
