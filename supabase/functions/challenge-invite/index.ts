// 모으는 중인 도전에 연결된 사람 한 명 초대하기. 두 번째 사람부터 여럿이 도전 만들기 기능이 필요해요. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS, groupAllowed } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-invite", async ({ userId, admin, body }) => {
  const id = String(body.challenge_id ?? "");
  const member = String(body.user_id ?? "");
  if (!id || !member) throw new ApiError("BAD_REQUEST", 400);
  const { many, locked } = await groupAllowed(admin, userId);
  const { error } = await admin.rpc("challenge_invite", { p_user: userId, p_id: id, p_member: member, p_many: many });
  if (locked && error?.message?.includes("FEATURE_LOCKED")) throw locked;
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
