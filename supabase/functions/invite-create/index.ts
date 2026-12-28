// 초대 코드와 공유 링크 만들기(7일). 개발 스펙 7.1, 8.5.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { CHALLENGE_ERRORS, groupAllowed } from "../_shared/challenge.ts";

// 도메인은 개발 스펙 13장에서 정해요. 정해지면 비밀 값 INVITE_BASE_URL만 바꿔요.
const BASE = Deno.env.get("INVITE_BASE_URL") ?? "https://mumchit.app/i/";

Deno.serve(handler("invite-create", async ({ userId, admin, body }) => {
  const kind = String(body.kind ?? "friend");
  if (kind !== "friend" && kind !== "challenge") throw new ApiError("BAD_REQUEST", 400, { field: "kind" });
  const challengeId = kind === "challenge" ? String(body.challenge_id ?? "") : null;
  if (kind === "challenge" && !challengeId) throw new ApiError("BAD_REQUEST", 400, { field: "challenge_id" });

  // 1:1 도전 링크는 한 사람만, 여럿이 도전 링크는 자리가 찰 때까지(GROUP_FULL) 쓸 수 있어요.
  let maxUses: number | null = null;
  if (kind === "challenge") {
    const { data: ch } = await admin.from("challenges").select("kind, creator, room").eq("id", challengeId).maybeSingle();
    if (!ch || ch.creator !== userId) throw new ApiError("BAD_REQUEST", 400, { field: "challenge_id" });
    if (ch.room) {
      // 모으는 도전은 링크가 하나예요. 이미 만들었으면 같은 링크를 돌려줘요.
      const { many, locked } = await groupAllowed(admin, userId);
      const { data: link, error } = await admin.rpc("challenge_link", { p_user: userId, p_id: challengeId, p_many: many });
      if (locked && error?.message?.includes("FEATURE_LOCKED")) throw locked;
      sqlError(error, CHALLENGE_ERRORS);
      return { code: link.code, url: BASE + link.code, expires_at: link.expires_at };
    }
    maxUses = ch.kind === "duel" ? 1 : null;
  }
  const { data, error } = await admin.rpc("create_invite", {
    p_user: userId,
    p_kind: kind,
    p_challenge: challengeId,
    p_max_uses: maxUses,
  });
  sqlError(error, { PROFILE_REQUIRED: 409 });
  return { code: data.code, url: BASE + data.code, expires_at: data.expires_at };
}, { limit: [60, 3600] }));
