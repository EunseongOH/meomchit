// 초대 수락: 친구 맺기. 도전 초대는 도전 단계에서 같은 트랜잭션에 참가 처리를 더해요. 개발 스펙 7.1, 9.3.
import { ApiError, handler, requireFeature, sqlError } from "../_shared/http.ts";
import { appChoice, CHALLENGE_ERRORS } from "../_shared/challenge.ts";

Deno.serve(handler("invite-accept", async ({ userId, admin, body }) => {
  const code = String(body.code ?? "").trim();
  if (!code) throw new ApiError("BAD_REQUEST", 400, { field: "code" });

  const { count } = await admin.from("friendships").select("*", { count: "exact", head: true })
    .or(`user_a.eq.${userId},user_b.eq.${userId}`);
  await requireFeature(admin, userId, "friends.max", count ?? 0);

  // 도전 링크면 앱과 목표를 같이 받아요(9.3의 4번).
  const choice = body.app ? appChoice(body) : null;
  const { data, error } = await admin.rpc("accept_invite", {
    p_user: userId, p_code: code,
    p_app: choice?.app ?? null, p_app_label: choice?.label ?? null, p_goal: choice?.goal ?? null, p_baseline: choice?.baseline ?? null,
  });
  sqlError(error, {
    ...CHALLENGE_ERRORS,
    INVITE_EXPIRED: 410, INVITE_CANCELED: 410, INVITE_SELF: 409, INVITE_BLOCKED: 409, INVITE_TAKEN: 409,
  });
  const { data: inviter } = await admin.from("profiles").select("id, nickname").eq("id", data.inviter).single();
  return { kind: data.kind, challenge_id: data.challenge_id, friend: inviter };
}));
