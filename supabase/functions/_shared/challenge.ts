// 도전 함수들이 같이 쓰는 입력 검사와 오류 표
import { ApiError } from "./http.ts";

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
