// 로그인했지만 만 14세 미만이라 가입하지 않을 때, 방금 받은 로그인 정보를 바로 지워요. 가입을 마친 계정은 지우지 않아요.
import { ApiError, handler } from "../_shared/http.ts";

Deno.serve(handler("signup-cancel", async ({ userId, admin }) => {
  const { data } = await admin.from("profiles").select("id").eq("id", userId).maybeSingle();
  if (data) throw new ApiError("BAD_REQUEST", 400);
  const { error } = await admin.auth.admin.deleteUser(userId);
  if (error) throw error;
  return { ok: true };
}));
