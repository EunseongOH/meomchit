// 도전 앱 제한 해제 허락 요청. 다른 참가자에게 푸시, 12시간 뒤 만료. 개발 스펙 7.1, 9.4.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS } from "../_shared/challenge.ts";

const KINDS = ["unlock", "pause", "loosen"];
const DURATIONS = ["1h", "today", "until_end"];

Deno.serve(handler("unlock-request", async ({ userId, admin, body }) => {
  const kind = String(body.kind ?? "unlock");
  const duration = String(body.duration ?? "1h");
  if (!KINDS.includes(kind) || !DURATIONS.includes(duration)) throw new ApiError("BAD_REQUEST", 400);
  const app = String(body.app ?? "");
  if (!/^[a-zA-Z0-9_.]{3,200}$/.test(app)) throw new ApiError("BAD_REQUEST", 400, { field: "app" });
  const reason = body.reason ? String(body.reason).slice(0, 40) : null;
  const { data, error } = await admin.rpc("unlock_request", {
    p_user: userId, p_challenge: String(body.challenge_id ?? ""), p_app: app,
    p_kind: kind, p_duration: duration, p_reason: reason,
  });
  sqlError(error, CHALLENGE_ERRORS);
  return { request_id: data };
}));
