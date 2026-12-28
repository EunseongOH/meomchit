// 설정에서 닉네임 바꾸기. 규칙과 중복 확인은 첫 로그인과 같아요. 기능 명세 7.1.
import { ApiError, handler } from "../_shared/http.ts";
import { checkNickname, ensureFree } from "../_shared/nickname.ts";

Deno.serve(handler("nickname-change", async ({ userId, admin, body }) => {
  const nickname = checkNickname(body.nickname);
  await ensureFree(admin, nickname, userId);

  const { data, error } = await admin
    .from("profiles")
    .update({ nickname })
    .eq("id", userId)
    .is("deleted_at", null)
    .select("id")
    .maybeSingle();
  if (error?.code === "23505") throw new ApiError("NICKNAME_TAKEN", 409);
  if (error) throw error;
  if (!data) throw new ApiError("PROFILE_REQUIRED", 409);
  return { nickname };
}, { limit: [20, 3600] }));
