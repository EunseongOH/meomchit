// 초대한 사람이 앱에서 답하기. 자기에게 온 부탁에만 답할 수 있어요.
import { ApiError, handler } from "../_shared/http.ts";
import { isUuid, saveAnswer } from "../_shared/guardian.ts";

Deno.serve(handler("guardian-respond", async ({ userId, admin, body }) => {
  if (!isUuid(body.id) || typeof body.agree !== "boolean") throw new ApiError("BAD_REQUEST", 400);
  return await saveAnswer(admin, body.id, userId, body);
}));
