// 차단. 친구 끊기와 같고, 서로 초대와 응원을 받지 않아요. 상대에게 알리지 않아요. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";

Deno.serve(handler("friend-block", async ({ userId, admin, body }) => {
  const other = String(body.user_id ?? "");
  if (!other) throw new ApiError("BAD_REQUEST", 400, { field: "user_id" });
  const { error } = await admin.rpc("friend_block", { p_user: userId, p_other: other });
  sqlError(error, { BAD_REQUEST: 400 });
  return { ok: true };
}));
