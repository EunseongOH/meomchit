// 보호자가 링크(/g/{code})에서 답하기: 동의 메일 받기, 다시 받기, 동의하지 않기, 답했는지 확인하기.
// 보호자는 앱도 로그인도 필요 없어서 링크의 긴 코드로 확인해요.
import { ApiError, publicHandler } from "../_shared/http.ts";
import { answer } from "../_shared/guardian.ts";

Deno.serve(publicHandler("guardian-answer", async (admin, body) => {
  const code = String(body.code ?? "");
  if (!/^[0-9a-f]{32}$/.test(code)) throw new ApiError("GUARDIAN_CLOSED", 410);
  const { data: r, error } = await admin.from("guardian_requests").select("id, status, expires_at, mail_hint, lang").eq("code", code).maybeSingle();
  if (error) throw error;
  if (!r) throw new ApiError("GUARDIAN_CLOSED", 410);
  if (typeof body.agree !== "boolean") {
    const late = r.status === "pending" && new Date(r.expires_at) < new Date();
    return { status: late ? "expired" : r.status, mail_hint: late ? null : r.mail_hint, lang: r.lang };
  }
  return await answer(admin, r.id, null, body);
}));
