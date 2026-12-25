// 응원(친구마다 하루 1번), 푸시는 notify_queue로. 개발 스펙 7.1.
import { ApiError, handler, sqlError } from "../_shared/http.ts";

const MAX_TEXT = 100;

Deno.serve(handler("cheer-send", async ({ userId, admin, body }) => {
  const to = String(body.to_user ?? "");
  const text = String(body.text ?? "").trim();
  if (!to) throw new ApiError("BAD_REQUEST", 400, { field: "to_user" });
  if (!text || text.length > MAX_TEXT) throw new ApiError("BAD_REQUEST", 400, { field: "text" });
  const { data, error } = await admin.rpc("cheer_send", {
    p_user: userId, p_to: to, p_text: text, p_challenge: body.challenge_id ?? null,
  });
  sqlError(error, { FRIEND_REQUIRED: 403, CHEER_LIMIT: 429, PRESET_ONLY: 409 });
  return { cheer_id: data };
}));
