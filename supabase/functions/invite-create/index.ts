// 초대 코드와 공유 링크 만들기(7일). 개발 스펙 7.1, 8.5.
import { ApiError, handler, sqlError } from "../_shared/http.ts";

// 도메인은 개발 스펙 13장에서 정해요. 정해지면 비밀 값 INVITE_BASE_URL만 바꿔요.
const BASE = Deno.env.get("INVITE_BASE_URL") ?? "https://mumchit.app/i/";

Deno.serve(handler("invite-create", async ({ userId, admin, body }) => {
  const kind = String(body.kind ?? "friend");
  if (kind !== "friend" && kind !== "challenge") throw new ApiError("BAD_REQUEST", 400, { field: "kind" });
  const challengeId = kind === "challenge" ? String(body.challenge_id ?? "") : null;
  if (kind === "challenge" && !challengeId) throw new ApiError("BAD_REQUEST", 400, { field: "challenge_id" });

  const { data, error } = await admin.rpc("create_invite", {
    p_user: userId,
    p_kind: kind,
    p_challenge: challengeId,
    // 도전 링크는 한 사람만, 친구 링크는 여러 번 쓸 수 있어요.
    p_max_uses: kind === "challenge" ? 1 : null,
  });
  sqlError(error, { PROFILE_REQUIRED: 409 });
  return { code: data.code, url: BASE + data.code, expires_at: data.expires_at };
}));
