// 내 정보 파일 내려받기용 서명 URL(10분). 준비된 지 7일이 지나면 받을 수 없어요. 개발 스펙 7.1.
import { ApiError, handler } from "../_shared/http.ts";

const TEN_MINUTES = 600;

Deno.serve(handler("export-download-url", async ({ userId, admin }) => {
  const { data: row, error: rowError } = await admin.from("export_requests").select("object_path, expires_at")
    .eq("user_id", userId).eq("status", "ready").gt("expires_at", new Date().toISOString())
    .order("created_at", { ascending: false }).limit(1).maybeSingle();
  if (rowError) throw rowError;
  if (!row) throw new ApiError("NO_EXPORT", 404);
  const { data, error } = await admin.storage.from("exports").createSignedUrl(row.object_path, TEN_MINUTES);
  if (error || !data) throw new ApiError("NO_EXPORT", 404);
  return { signed_url: data.signedUrl, expires_at: row.expires_at };
}, { limit: [60, 3600], store: false }));
