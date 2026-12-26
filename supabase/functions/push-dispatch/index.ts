// 1분마다 pg_cron(pg_net)이 불러요. notify_queue를 꺼내 FCM으로 보내요. 개발 스펙 7.2, 8.3.
// 사용자 요청이 아니라서 인증 대신 x-cron-secret 헤더를 Vault의 cron_secret과 맞춰 봐요.
import { ApiError, adminClient } from "../_shared/http.ts";
import { sendData } from "../_shared/fcm.ts";

type Row = { id: number; user_id: string; type: string; payload: Record<string, unknown>; tokens: string[]; actor_nickname: string | null };

Deno.serve(async (req) => {
  try {
    const admin = adminClient();
    const { data: valid } = await admin.rpc("cron_secret_valid", { p_secret: req.headers.get("x-cron-secret") ?? "" });
    if (valid !== true) throw new ApiError("UNAUTHENTICATED", 401);
    const { data, error } = await admin.rpc("notify_claim", { p_limit: 100 });
    if (error) throw error;
    const failed: number[] = [];
    let sent = 0;
    for (const row of (data ?? []) as Row[]) {
      const payload: Record<string, string> = { type: row.type, notify_id: String(row.id) }; // 같은 알림이 두 번 가도 앱이 하나로 보여줘요
      for (const [k, v] of Object.entries(row.payload ?? {})) if (v !== null && v !== undefined) payload[k] = String(v);
      if (row.actor_nickname) payload.actor_nickname = row.actor_nickname;
      try {
        const { ok, dead } = await sendData(row.tokens ?? [], payload);
        if (dead.length) await admin.from("devices").update({ fcm_token: null }).in("fcm_token", dead);
        if (ok) sent++;
        else failed.push(row.id);
      } catch {
        failed.push(row.id);
      }
    }
    if (failed.length) await admin.rpc("notify_requeue", { p_ids: failed });
    // 로그에는 개수만 남겨요(닉네임과 문구는 남기지 않아요).
    console.log("push-dispatch", { sent, failed: failed.length });
    return new Response(JSON.stringify({ sent, failed: failed.length }), { headers: { "content-type": "application/json" } });
  } catch (e) {
    const status = e instanceof ApiError ? e.status : 500;
    return new Response(JSON.stringify({ error: { code: e instanceof ApiError ? e.code : "INTERNAL" } }), { status });
  }
});
