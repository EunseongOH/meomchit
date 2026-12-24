// 받은 도전 수락이나 거절. 모으는 도전은 참여한 뒤에도 시작 전이면 취소할 수 있어요. 모두 답하면 시작 시각을 정해요. 개발 스펙 7.1, 9.2.
import { handler, sqlError } from "../_shared/http.ts";
import { appChoice, CHALLENGE_ERRORS, checkBlocked } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-respond", async ({ userId, admin, body }) => {
  const accept = body.accept === true;
  const choice = accept ? appChoice(body) : { app: null, label: null, goal: null, baseline: null };
  if (accept) await checkBlocked(admin, userId, String(body.challenge_id ?? ""), body);
  const { error } = await admin.rpc("challenge_respond", {
    p_user: userId, p_id: String(body.challenge_id ?? ""), p_accept: accept,
    p_app: choice.app, p_app_label: choice.label, p_goal: choice.goal, p_baseline: choice.baseline,
  });
  sqlError(error, CHALLENGE_ERRORS);
  const { data } = await admin.from("challenges").select("id, status, criterion, starts_at, ends_at").eq("id", body.challenge_id).single();
  return data;
}));
