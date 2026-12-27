// 백업 내려받기용 서명 URL(10분). 개발 스펙 7.1, 9.6.
import { ApiError, handler } from "../_shared/http.ts";

const TEN_MINUTES = 600;

Deno.serve(handler("backup-download-url", async ({ userId, admin }) => {
  const { data: row } = await admin.from("backups").select("object_path, created_at, days, apps").eq("user_id", userId).maybeSingle();
  if (!row) throw new ApiError("NO_BACKUP", 404);
  const { data, error } = await admin.storage.from("backups").createSignedUrl(row.object_path, TEN_MINUTES);
  if (error || !data) throw new ApiError("NO_BACKUP", 404);
  return { signed_url: data.signedUrl, created_at: row.created_at, days: row.days, apps: row.apps };
}, { limit: [60, 3600], store: false }));
