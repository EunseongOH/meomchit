// 살아 있음 신호(15분, 도전이 없으면 6시간). 기록 기기만 받아요. 개발 스펙 7.1, 8.2.
import { ApiError, handler } from "../_shared/http.ts";

Deno.serve(handler("heartbeat", async ({ userId, admin, body }) => {
  const deviceId = String(body.device_id ?? "");
  const { data: profile } = await admin.from("profiles").select("record_device_id").eq("id", userId).maybeSingle();
  if (!profile) throw new ApiError("PROFILE_REQUIRED", 409);
  if (profile.record_device_id !== deviceId) throw new ApiError("NOT_RECORD_DEVICE", 409);

  const { error } = await admin.from("devices")
    .update({ accessibility_on: body.accessibility_on === true, last_seen_at: new Date().toISOString() })
    .eq("id", deviceId)
    .eq("user_id", userId);
  if (error) throw error;
  return { ok: true };
}));
