// 탈퇴. 확인 문구를 검사하고 account_delete로 정리해요. 개발 스펙 8.6.
import { ApiError, handler } from "../_shared/http.ts";

const CONFIRM = "탈퇴하겠습니다";

Deno.serve(handler("account-delete", async ({ userId, token, admin, body }) => {
  const text = String(body.confirm_text ?? "").replace(/\s/g, "");
  if (text !== CONFIRM) throw new ApiError("CONFIRM_MISMATCH", 422);
  const { error } = await admin.rpc("account_delete", { p_user: userId });
  if (error) throw error;
  // 세션을 끝내서 다른 기기에서도 다시 로그인해야 해요.
  // signOut은 사용자 id가 아니라 로그인 토큰을 받아요.
  const { error: signOutError } = await admin.auth.admin.signOut(token, "global");
  if (signOutError) console.error("account-delete signOut", signOutError.message);
  return { deleted: true };
}));
