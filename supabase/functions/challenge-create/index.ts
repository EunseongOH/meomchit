// 도전 만들기. 지금 앱은 room으로 먼저 만들고, challenge-invite와 invite-create로 사람을 모아요.
// room이 없으면 예전 앱이에요: 1:1은 친구 1명, 여럿이는 친구 2~5명, 링크 도전은 상대 없이 만들어요.
// 개발 스펙 7.1, 9.2, 9.3.
import { ApiError, handler, requireFeature, sqlError } from "../_shared/http.ts";
import { dayStartMin } from "../_shared/day_start.ts";
import { appChoice, CHALLENGE_ERRORS, CRITERIA, DAYS } from "../_shared/challenge.ts";

Deno.serve(handler("challenge-create", async ({ userId, admin, body }) => {
  const room = body.room === true;
  const kind = String(body.kind ?? "duel");
  if (kind !== "duel" && kind !== "group") throw new ApiError("BAD_REQUEST", 400, { field: "kind" });
  const members = Array.isArray(body.members) ? body.members.map(String) : [];
  const days = Number(body.days);
  if (!DAYS.includes(days)) throw new ApiError("BAD_REQUEST", 400, { field: "days" });
  const criterion = String(body.criterion ?? "fewer_opens");
  if (!CRITERIA.includes(criterion) || (room && criterion === "most_reduced")) throw new ApiError("BAD_REQUEST", 400, { field: "criterion" });
  const bet = body.bet ? String(body.bet).slice(0, 30) : null;
  const mine = appChoice(body);
  // 고르지 않는 예전 앱이면 만든 사람의 설정으로 정해져요.
  const dayStart = body.day_start_min === undefined || body.day_start_min === null ? null : dayStartMin(body.day_start_min);

  if (!room && kind === "group") await requireFeature(admin, userId, "group_challenge.create");
  // 내가 만들었거나 참여한 도전만 세요. 아직 답하지 않은 초대 때문에 새로 못 만들면 안 돼요.
  const { data: active } = await admin.from("challenge_members")
    .select("challenge_id, challenges!inner(status)")
    .eq("user_id", userId).eq("accept", "accepted").is("forfeited_at", null)
    .in("challenges.status", ["sent", "waiting", "active"]);
  try {
    await requireFeature(admin, userId, "challenge.concurrent.max", active?.length ?? 0);
  } catch (e) {
    // 동시에 할 수 있는 도전 수는 요금제와 상관없는 규칙이라 전용 코드로 알려요.
    if (e instanceof ApiError && e.code === "FEATURE_LOCKED") throw new ApiError("TOO_MANY_CHALLENGES", 409, e.extra);
    throw e;
  }

  if (room) {
    const { data, error } = await admin.rpc("challenge_open", {
      p_user: userId, p_days: days, p_criterion: criterion, p_bet: bet,
      p_app: mine.app, p_app_label: mine.label, p_goal: mine.goal, p_baseline: mine.baseline, p_day_start: dayStart,
    });
    sqlError(error, CHALLENGE_ERRORS);
    return { challenge_id: data };
  }

  const { data, error } = await admin.rpc("challenge_create", {
    p_user: userId, p_kind: kind, p_members: members, p_days: days, p_criterion: criterion, p_bet: bet,
    p_app: mine.app, p_app_label: mine.label, p_goal: mine.goal, p_baseline: mine.baseline,
  });
  sqlError(error, CHALLENGE_ERRORS);
  return { challenge_id: data };
}));
