// 로그아웃한 휴대폰에는 알림을 보내지 않아요. 알림에는 다른 사람의 닉네임이 들어 있어요. 다시 로그인하면 device-register가 되돌려요.
import { ApiError, handler, isUuid } from "../_shared/http.ts";

Deno.serve(handler("device-signout", async ({ userId, admin, body }) => {
  if (!isUuid(body.device_id)) throw new ApiError("BAD_REQUEST", 400, { field: "device_id" });
  const { error } = await admin.from("devices").update({ fcm_token: null }).eq("id", body.device_id).eq("user_id", userId);
  if (error) throw error;
  return { ok: true };
}));
