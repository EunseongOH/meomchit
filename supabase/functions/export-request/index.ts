// 내 정보 내려받기 예약(30일에 1번). 파일은 예약 작업(storage-jobs)이 만들고 준비되면 푸시해요. 개발 스펙 7.1.
import { ApiError, handler } from "../_shared/http.ts";

const COOLDOWN_DAYS = 30;

Deno.serve(handler("export-request", async ({ userId, admin }) => {
  const since = new Date(Date.now() - COOLDOWN_DAYS * 24 * 60 * 60 * 1000).toISOString();
  const { data: recent } = await admin.from("export_requests")
    .select("created_at").eq("user_id", userId).neq("status", "failed").gte("created_at", since)
    .order("created_at", { ascending: false }).limit(1).maybeSingle();
  if (recent) {
    const next = new Date(new Date(recent.created_at).getTime() + COOLDOWN_DAYS * 24 * 60 * 60 * 1000);
    throw new ApiError("EXPORT_COOLDOWN", 429, { next_available_at: next.toISOString() });
  }
  const { data, error } = await admin.from("export_requests").insert({ user_id: userId }).select("id, status, created_at").single();
  if (error) throw error;
  return data;
}, { limit: [20, 3600] }));
