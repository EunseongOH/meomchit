// 요청한 사람이 허락 요청을 취소해요. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("unlock-cancel", async ({ userId, admin, body }) => {
  const id = String(body.request_id ?? "");
  if (!id) throw new ApiError("BAD_REQUEST", 400, { field: "request_id" });
  const { error } = await admin.rpc("unlock_cancel", { p_user: userId, p_request: id });
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
