// 백업 올리기용 서명 URL(10분). 사용자마다 파일 하나를 덮어써요. 개발 스펙 7.1, 9.6.
import { handler } from "../_shared/http.ts";

Deno.serve(handler("backup-upload-url", async ({ userId, admin, body }) => {
  const path = `${userId}/backup.json.gz`;
  const { data, error } = await admin.storage.from("backups").createSignedUploadUrl(path, { upsert: true });
  if (error) throw error;
  // 백업 제안 화면에 보여줄 요약. 올리기가 끝나기 전에 적혀도 내려받기에서 파일이 없으면 NO_BACKUP이에요.
  const { error: rowError } = await admin.from("backups").upsert({
    user_id: userId,
    object_path: path,
    size_bytes: Number(body.size_bytes ?? 0) || null,
    days: Number(body.days ?? 0) || null,
    apps: Number(body.apps ?? 0) || null,
    created_at: new Date().toISOString(),
  });
  if (rowError) throw rowError;
  return { signed_url: data.signedUrl, token: data.token, path };
}, { limit: [60, 3600], store: false }));
