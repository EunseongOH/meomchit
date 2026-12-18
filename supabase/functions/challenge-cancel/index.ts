// 시작 전 취소, 참가자에게 푸시. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-cancel", async ({ userId, admin, body }) => {
  const id = String(body.challenge_id ?? "");
  if (!id) throw new ApiError("BAD_REQUEST", 400, { field: "challenge_id" });
  const { error } = await admin.rpc("challenge_cancel", { p_user: userId, p_id: id });
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
