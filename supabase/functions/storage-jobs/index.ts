// Storage 파일이 걸린 예약 작업. pg_cron(pg_net)이 불러요. 개발 스펙 7.2, 8.6.
// exports: 내 정보 파일 만들기. cleanup: 기한이 지난 파일과 탈퇴 30일 지난 계정 지우기.
// 사용자 요청이 아니라서 인증 대신 x-cron-secret 헤더를 Vault의 cron_secret과 맞춰 봐요.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { strToU8, zipSync } from "npm:fflate@0.8.2";
import { adminClient, ApiError } from "../_shared/http.ts";
import { appLang } from "../_shared/lang.ts";
import { presetText } from "../_shared/presets.ts";
import { emptyFolder, PAGE, removeInviteCards } from "../_shared/storage.ts";

async function buildExport(admin: SupabaseClient, id: string, userId: string) {
  const { data, error } = await admin.rpc("export_data", { p_user: userId });
  if (error) throw error;
  const { data: profile } = await admin.from("profiles").select("lang").eq("id", userId).maybeSingle();
  const text = presetText(JSON.stringify(data, null, 2), appLang(profile?.lang) ?? "ko");
  const files: Record<string, Uint8Array> = { "account.json": strToU8(text) };

  const { data: backup, error: backupError } = await admin.from("backups").select("object_path").eq("user_id", userId).maybeSingle();
  if (backupError) throw backupError;
  if (backup) {
    // 백업 줄은 올리기 전에 먼저 생겨서 파일이 없을 수 있어요. 폴더를 먼저 보고 있을 때만 담아요.
    const { data: list, error: listError } = await admin.storage.from("backups").list(userId, { limit: PAGE });
    if (listError) throw listError;
    if (list?.some((f) => `${userId}/${f.name}` === backup.object_path)) {
      const { data: file, error: fileError } = await admin.storage.from("backups").download(backup.object_path);
      if (fileError) throw fileError;
      files["backup.json.gz"] = new Uint8Array(await file.arrayBuffer());
    }
  }

  const path = `${userId}/${id}.zip`;
  const { error: uploadError } = await admin.storage.from("exports")
    .upload(path, zipSync(files), { contentType: "application/zip", upsert: true });
  if (uploadError) throw uploadError;
  const { error: finishError } = await admin.rpc("export_finish", { p_id: id, p_path: path });
  if (finishError) throw finishError;
}

async function exportsJob(admin: SupabaseClient) {
  const { data, error } = await admin.rpc("export_claim", { p_limit: 3 });
  if (error) throw error;
  let done = 0, failed = 0;
  for (const row of (data ?? []) as { id: string; user_id: string }[]) {
    try {
      await buildExport(admin, row.id, row.user_id);
      done++;
    } catch (e) {
      // working으로 남아서 10분 뒤에 다시 해요.
      failed++;
      console.error("storage-jobs export", e instanceof Error ? e.message : "unknown");
    }
  }
  return { done, failed };
}

async function cleanupJob(admin: SupabaseClient) {
  let files = 0, accounts = 0, failed = 0;

  const { data: old, error } = await admin.from("export_requests").select("id, object_path")
    .eq("status", "ready").lt("expires_at", new Date().toISOString()).limit(PAGE);
  if (error) throw error;
  for (const row of old ?? []) {
    try {
      const { error: removeError } = await admin.storage.from("exports").remove([row.object_path]);
      if (removeError) throw removeError;
      const { error: rowError } = await admin.from("export_requests").update({ status: "expired", object_path: null }).eq("id", row.id);
      if (rowError) throw rowError;
      files++;
    } catch (e) {
      failed++;
      console.error("storage-jobs expire", e instanceof Error ? e.message : "unknown");
    }
  }

  try {
    files += await removeInviteCards(admin);
  } catch (e) {
    failed++;
    console.error("storage-jobs cards", e instanceof Error ? e.message : "unknown");
  }

  const { data: ids, error: idsError } = await admin.rpc("accounts_to_purge");
  if (idsError) throw idsError;
  for (const id of (ids ?? []) as string[]) {
    // 파일을 먼저 지워요. 실패하면 계정이 남아 있어서 다음 날 다시 해요.
    try {
      await emptyFolder(admin, "backups", id);
      await emptyFolder(admin, "exports", id);
      await removeInviteCards(admin, id);
      const { data: purged, error: purgeError } = await admin.rpc("purge_account", { p_user: id });
      if (purgeError) throw purgeError;
      if (purged) accounts++;
    } catch (e) {
      failed++;
      console.error("storage-jobs purge", e instanceof Error ? e.message : "unknown");
    }
  }

  const { error: requestsError } = await admin.rpc("cleanup_processed_requests");
  if (requestsError) throw requestsError;
  return { files, accounts, failed };
}

Deno.serve(async (req) => {
  try {
    const admin = adminClient();
    const { data: valid } = await admin.rpc("cron_secret_valid", { p_secret: req.headers.get("x-cron-secret") ?? "" });
    if (valid !== true) throw new ApiError("UNAUTHENTICATED", 401);
    const { job } = await req.json().catch(() => ({}));
    if (job !== "exports" && job !== "cleanup") throw new ApiError("BAD_REQUEST", 400);
    const result = job === "exports" ? await exportsJob(admin) : await cleanupJob(admin);
    // 로그에는 개수만 남겨요.
    console.log("storage-jobs", job, result);
    return new Response(JSON.stringify(result), { headers: { "content-type": "application/json" } });
  } catch (e) {
    if (!(e instanceof ApiError)) console.error("storage-jobs", e instanceof Error ? e.message : "unknown");
    const status = e instanceof ApiError ? e.status : 500;
    return new Response(JSON.stringify({ error: { code: e instanceof ApiError ? e.code : "INTERNAL" } }), { status });
  }
});
