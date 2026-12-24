// 도전 함수들이 같이 쓰는 입력 검사와 오류 표
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { ApiError, requireFeature } from "./http.ts";

export const CHALLENGE_ERRORS: Record<string, number> = {
  PROFILE_REQUIRED: 409,
  FRIEND_REQUIRED: 403,
  GOAL_REQUIRED: 422,
  APP_IN_OTHER_CHALLENGE: 409,
  CHALLENGE_EXPIRED: 410,
  ALREADY_STARTED: 410,
  NOT_ENOUGH_MEMBERS: 409,
  DAY_OUT_OF_RANGE: 422,
  NOT_RECORD_DEVICE: 409,
  GROUP_FULL: 409,
  APP_MUST_MATCH: 422,
  BAD_REQUEST: 400,
  REQUEST_PENDING: 409,
  REQUEST_COOLDOWN: 429,
  REQUEST_CLOSED: 410,
};

/** 도전 기간과 기준. 기능 명세 8장. */
export const DAYS = [3, 7, 14];
export const CRITERIA = ["fewer_opens", "goal_days", "most_reduced"];

export type AppChoice = { app: string; label: string; goal: number | null; baseline: number | null };

/** 참가자가 고른 앱과 목표, 도전 전 평균 */
export function appChoice(body: Record<string, unknown>): AppChoice {
  const app = String(body.app ?? "");
  if (!/^[a-zA-Z0-9_.]{3,200}$/.test(app)) throw new ApiError("BAD_REQUEST", 400, { field: "app" });
  const goal = body.goal === undefined || body.goal === null ? null : Number(body.goal);
  if (goal !== null && (!Number.isInteger(goal) || goal < 0 || goal > 200)) throw new ApiError("BAD_REQUEST", 400, { field: "goal" });
  const baseline = body.baseline === undefined || body.baseline === null ? null : Number(body.baseline);
  return { app, label: String(body.app_label ?? app).slice(0, 40), goal, baseline: Number.isFinite(baseline) ? baseline : null };
}

/**
 * 여럿이 도전을 만들 수 있는지. 한 사람까지는 누구나 초대하고, 두 번째부터 막혀요.
 * 막힐 때 앱이 안내를 보여줄 수 있게 그때의 오류를 함께 돌려줘요.
 */
export async function groupAllowed(admin: SupabaseClient, userId: string): Promise<{ many: boolean; locked: ApiError | null }> {
  try {
    await requireFeature(admin, userId, "group_challenge.create");
    return { many: true, locked: null };
  } catch (e) {
    if (e instanceof ApiError && e.code === "FEATURE_LOCKED") return { many: false, locked: e };
    throw e;
  }
}

/** 내가 차단한 사람이 있는 도전이면 참여하기 전에 한 번 알려요. 확인했으면(ok_blocked) 그대로 참여해요. */
export async function checkBlocked(admin: SupabaseClient, userId: string, challengeId: string, body: Record<string, unknown>) {
  if (body.ok_blocked === true) return;
  const { data, error } = await admin.rpc("challenge_has_blocked", { p_user: userId, p_id: challengeId });
  if (error) throw error;
  if (data === true) throw new ApiError("BLOCKED_MEMBER", 409);
}
