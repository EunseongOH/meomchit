// 허락 요청에 투표. 과반이 정해지면 approved 또는 denied. 개발 스펙 7.1, 9.4.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("unlock-vote", async ({ userId, admin, body }) => {
  const id = String(body.request_id ?? "");
  if (!id) throw new ApiError("BAD_REQUEST", 400, { field: "request_id" });
  const { data, error } = await admin.rpc("unlock_vote", { p_user: userId, p_request: id, p_approve: body.approve === true });
  sqlError(error, CHALLENGE_ERRORS);
  return { status: data };
}));
