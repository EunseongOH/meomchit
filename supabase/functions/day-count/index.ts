// 도전 앱의 하루 연 횟수. 같은 날은 마지막 값으로 덮어써요. 기록 기기만 받아요. 개발 스펙 7.1, 8.2.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("day-count", async ({ userId, admin, body }) => {
  const dayKey = String(body.day_key ?? "");
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dayKey)) throw new ApiError("BAD_REQUEST", 400, { field: "day_key" });
  const opens = Number(body.opens);
  if (!Number.isInteger(opens) || opens < 0 || opens > 100_000) throw new ApiError("BAD_REQUEST", 400, { field: "opens" });
  const { error } = await admin.rpc("day_count", {
    p_user: userId, p_id: String(body.challenge_id ?? ""), p_day: dayKey, p_opens: opens,
    p_gap: Math.min(Math.max(Math.trunc(Number(body.gap_minutes ?? 0)) || 0, 0), 1440), p_device: String(body.device_id ?? ""),
  });
  sqlError(error, CHALLENGE_ERRORS);
  return { ok: true };
}));
