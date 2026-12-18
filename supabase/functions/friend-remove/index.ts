// 친구 끊기. 진행 중 1:1 도전은 무효로. 개발 스펙 7.1.
import { ApiError, handler } from "../_shared/http.ts";

Deno.serve(handler("friend-remove", async ({ userId, admin, body }) => {
  const other = String(body.user_id ?? "");
  if (!other) throw new ApiError("BAD_REQUEST", 400, { field: "user_id" });
  const { error } = await admin.rpc("friend_remove", { p_user: userId, p_other: other });
  if (error) throw error;
  return { ok: true };
}));
