// FCM HTTP v1 보내기. 서비스 계정 키(JSON)는 Supabase 비밀 값 FCM_SERVICE_ACCOUNT에만 둬요. 개발 스펙 8.3.

import { googleAccessToken, type ServiceAccount } from "./google.ts";

/** 데이터 메시지만 보내요. 문구는 앱이 닉네임과 님 규칙에 맞춰 만들어요. 실패한 토큰 목록을 돌려줘요. */
export async function sendData(tokens: string[], data: Record<string, string>): Promise<{ ok: boolean; dead: string[] }> {
  const raw = Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!raw) return { ok: false, dead: [] };
  const sa = JSON.parse(raw) as ServiceAccount;
  const token = await googleAccessToken(sa, "https://www.googleapis.com/auth/firebase.messaging");
  let ok = tokens.length === 0;
  const dead: string[] = [];
  for (const t of tokens) {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
      // 기기 등록은 Firebase 설치 ID(FID)로 해요. 등록 토큰(token 필드)은 Firebase가 지원 중단했어요.
      body: JSON.stringify({ message: { fid: t, data, android: { priority: "high" } } }),
    });
    if (res.ok) ok = true;
    else if (res.status === 404 || res.status === 400) dead.push(t);
  }
  return { ok, dead };
}
