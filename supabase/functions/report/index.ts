// 신고 저장. 운영자는 reports 표에서 확인해요. 개발 스펙 7.1.
import { ApiError, handler } from "../_shared/http.ts";

const REASONS = ["spam", "abuse", "offensive", "impersonation", "other"];

Deno.serve(handler("report", async ({ userId, admin, body }) => {
  const target = body.target_user ? String(body.target_user) : null;
  const reason = String(body.reason ?? "");
  if (!target || !REASONS.includes(reason)) throw new ApiError("BAD_REQUEST", 400);
  const { error } = await admin.from("reports").insert({
    reporter: userId, target_user: target, cheer_id: body.cheer_id ?? null, reason,
  });
  if (error) throw error;
  console.log("report", { reporter: userId });
  return { ok: true };
}, { limit: [20, 3600] }));
