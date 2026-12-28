// 자녀 휴대폰이 부르는 함수: 보호자 동의 부탁 만들기, 초대한 사람에게 바로 부탁하기, 답 확인하기.
// 동의를 받기 전에는 계정을 만들 수 없어서 로그인 없이 불러요. 처음 받은 비밀 값을 가진 휴대폰만 답을 볼 수 있어요.
import { ApiError, clientIp, isUuid, peppered, publicHandler, rateLimit, sha256, sqlError } from "../_shared/http.ts";
import { GUARDIAN_ERRORS, guardianUrl, newToken, requireReady } from "../_shared/guardian.ts";

Deno.serve(publicHandler("guardian-request", async (admin, body, req) => {
  const action = String(body.action ?? "");
  await rateLimit(admin, `guardian-request:${await peppered(clientIp(req))}`, [120, 60]);

  if (action === "create") {
    requireReady();
    const secret = newToken();
    const { data, error } = await admin.rpc("guardian_ask", {
      p_code: newToken(), p_secret_hash: await sha256(secret), p_ip_hash: await peppered(clientIp(req)), p_lang: body.lang === "ja" ? "ja" : "ko",
    });
    sqlError(error, GUARDIAN_ERRORS);
    return { id: data.id, secret, url: guardianUrl(data.code), expires_at: data.expires_at };
  }

  if (!isUuid(body.id)) throw new ApiError("BAD_REQUEST", 400, { field: "id" });
  const hash = await sha256(String(body.secret ?? ""));

  if (action === "ask_inviter") {
    const { error } = await admin.rpc("guardian_ask_inviter", { p_id: body.id, p_secret_hash: hash, p_invite: String(body.invite ?? "") });
    sqlError(error, GUARDIAN_ERRORS);
    return { ok: true };
  }

  if (action === "status") {
    const { data, error } = await admin.from("guardian_requests").select("status, expires_at, asked_user")
      .eq("id", body.id).eq("secret_hash", hash).maybeSingle();
    if (error) throw error;
    if (!data) throw new ApiError("GUARDIAN_CLOSED", 410);
    const late = data.status === "pending" && new Date(data.expires_at) < new Date();
    return { status: late ? "expired" : data.status, asked_inviter: data.asked_user !== null };
  }
  throw new ApiError("BAD_REQUEST", 400, { field: "action" });
}));
