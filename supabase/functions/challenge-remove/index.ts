// 시작 전에 참여자를 빼거나, 답하지 않은 초대를 거두기. 만든 사람만 해요. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-remove", async ({ userId, admin, body }) => {
  const id = String(body.challenge_id ?? "");
  const member = String(body.user_id ?? "");
  if (!id || !member) throw new ApiError("BAD_REQUEST", 400);
  const { error } = await admin.rpc("challenge_remove", { p_user: userId, p_id: id, p_member: member });
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
