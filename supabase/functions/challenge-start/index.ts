// 여럿이 도전을 만든 사람이 먼저 시작(모으는 도전은 2명, 예전 여럿이 도전은 3명 이상). 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-start", async ({ userId, admin, body }) => {
  const id = String(body.challenge_id ?? "");
  if (!id) throw new ApiError("BAD_REQUEST", 400, { field: "challenge_id" });
  const { error } = await admin.rpc("challenge_start", { p_user: userId, p_id: id });
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
