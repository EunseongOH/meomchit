// 기기 등록. 이 기기를 기록 기기로 정하고, 이전 기록 기기에는 "다른 휴대폰에서 로그인" 푸시를 보내요. 개발 스펙 7.1.
import { ApiError, handler, isUuid, sqlError } from "../_shared/http.ts";
import { appLang } from "../_shared/lang.ts";

const text = (v: unknown, max: number) => (typeof v === "string" && v ? v.slice(0, max) : null);

Deno.serve(handler("device-register", async ({ userId, admin, body }) => {
  const deviceId = String(body.device_id ?? "");
  if (!isUuid(deviceId)) throw new ApiError("BAD_REQUEST", 400, { field: "device_id" });
  const { data, error } = await admin.rpc("register_device", {
    p_user: userId,
    p_device: deviceId,
    p_fcm_token: text(body.fcm_token, 4096),
    p_platform: body.platform === "ios" ? "ios" : "android",
    p_app_version: text(body.app_version, 40),
  });
  sqlError(error, { PROFILE_REQUIRED: 409 });

  const lang = appLang(body.lang);
  if (lang) {
    const { error: langError } = await admin.from("profiles").update({ lang }).eq("id", userId);
    if (langError) throw langError;
  }
  const { data: profile } = await admin.from("profiles").select("nickname, under14").eq("id", userId).maybeSingle();
  const { data: backup } = await admin.from("backups").select("created_at, days, apps").eq("user_id", userId).maybeSingle();
  const { data: entitlements } = await admin.rpc("entitlements_for", { p_user: userId });
  // 혜택 소식 받기: 가장 최근에 남긴 동의나 철회
  const { data: mk } = await admin.from("consents").select("agreed").eq("user_id", userId).eq("item", "marketing")
    .order("at", { ascending: false }).limit(1).maybeSingle();
  return { previous_device_id: data ?? null, nickname: profile?.nickname ?? null, backup: backup ?? null, entitlements, marketing: mk?.agreed ?? false, under14: profile?.under14 ?? false };
}));
