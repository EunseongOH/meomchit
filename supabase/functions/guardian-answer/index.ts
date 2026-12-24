// 보호자가 링크(/g/{code})에서 답하기. 보호자는 앱도 로그인도 필요 없어서 링크의 긴 코드로 확인해요.
import { ApiError, publicHandler } from "../_shared/http.ts";
import { saveAnswer } from "../_shared/guardian.ts";

Deno.serve(publicHandler("guardian-answer", async (admin, body) => {
  const code = String(body.code ?? "");
  if (!/^[0-9a-f]{32}$/.test(code)) throw new ApiError("GUARDIAN_CLOSED", 410);
  const { data: r, error } = await admin.from("guardian_requests").select("id, status, expires_at").eq("code", code).maybeSingle();
  if (error) throw error;
  if (!r) throw new ApiError("GUARDIAN_CLOSED", 410);
  if (typeof body.agree !== "boolean") {
    return { status: r.status === "pending" && new Date(r.expires_at) < new Date() ? "expired" : r.status };
  }
  return await saveAnswer(admin, r.id, null, body);
}));
