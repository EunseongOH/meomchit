// 내 설정 올리기: 공개 범위, 하루 시작 시간, 시간대, 앱 언어, 혜택 소식(광고성 알림) 수신 동의. 기능 명세 7.3, 6.2, API PUT /me/settings.
import { ApiError, handler } from "../_shared/http.ts";
import { appLang } from "../_shared/lang.ts";

const VISIBILITY = ["challenge_only", "all_apps", "hidden"];

Deno.serve(handler("settings-update", async ({ userId, admin, body }) => {
  const patch: Record<string, unknown> = {};

  if (body.visibility !== undefined) {
    const v = String(body.visibility);
    if (!VISIBILITY.includes(v)) throw new ApiError("BAD_REQUEST", 400, { field: "visibility" });
    // 도전 중에는 "보여주지 않기"를 고를 수 없어요(7.3).
    if (v === "hidden") {
      const { count } = await admin.from("challenge_members")
        .select("challenge_id, challenges!inner(status)", { count: "exact", head: true })
        .eq("user_id", userId)
        .in("challenges.status", ["waiting", "active"]);
      if ((count ?? 0) > 0) throw new ApiError("CHALLENGE_ACTIVE", 409);
    }
    patch.visibility = v;
  }
  if (body.day_start_min !== undefined) {
    const m = Number(body.day_start_min);
    if (!Number.isInteger(m) || m < 0 || m > 6 * 60 || m % 30 !== 0) throw new ApiError("BAD_REQUEST", 400, { field: "day_start_min" });
    patch.day_start_min = m;
  }
  if (body.tz !== undefined) {
    const tz = String(body.tz);
    if (tz.length < 1 || tz.length > 64) throw new ApiError("BAD_REQUEST", 400, { field: "tz" });
    patch.tz = tz;
  }
  if (body.lang !== undefined) {
    const lang = appLang(body.lang);
    if (!lang) throw new ApiError("BAD_REQUEST", 400, { field: "lang" });
    patch.lang = lang;
  }
  // 혜택 소식 받기: 켜고 끈 기록을 남겨요(정보통신망법 제50조, 동의와 철회 모두 기록).
  let marketing: boolean | undefined;
  if (body.marketing !== undefined) {
    if (typeof body.marketing !== "boolean") throw new ApiError("BAD_REQUEST", 400, { field: "marketing" });
    marketing = body.marketing;
    if (marketing) {
      const { data: me } = await admin.from("profiles").select("under14").eq("id", userId).maybeSingle();
      if (me?.under14) throw new ApiError("BAD_REQUEST", 400, { field: "marketing" });
    }
    const { error } = await admin.from("consents").upsert({
      user_id: userId, item: "marketing", version: "settings", agreed: marketing, at: new Date().toISOString(),
    });
    if (error?.code === "23503") throw new ApiError("PROFILE_REQUIRED", 409);
    if (error) throw error;
  }
  // 베타 테스트 참여 약관: 처음 동의한 시각을 남겨요.
  const beta = body.beta_terms;
  if (beta !== undefined) {
    if (typeof beta !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(beta)) throw new ApiError("BAD_REQUEST", 400, { field: "beta_terms" });
    const { error } = await admin.from("consents").upsert({ user_id: userId, item: "beta", version: beta, agreed: true },
      { onConflict: "user_id,item,version", ignoreDuplicates: true });
    if (error?.code === "23503") throw new ApiError("PROFILE_REQUIRED", 409);
    if (error) throw error;
  }
  if (Object.keys(patch).length === 0) {
    if (marketing === undefined && beta === undefined) throw new ApiError("BAD_REQUEST", 400);
    return marketing === undefined ? {} : { marketing };
  }

  const { data, error } = await admin.from("profiles").update(patch).eq("id", userId).select("visibility, day_start_min, tz").maybeSingle();
  if (error) throw error;
  if (!data) throw new ApiError("PROFILE_REQUIRED", 409);
  return marketing === undefined ? data : { ...data, marketing };
}));
