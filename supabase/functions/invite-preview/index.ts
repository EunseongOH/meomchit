// 초대 링크 웹 페이지와 앱의 초대 화면이 쓰는 공개 미리 보기. 닉네임과 초대 종류만 돌려줘요. 개발 스펙 8.5.
import { ApiError, publicHandler } from "../_shared/http.ts";

Deno.serve(publicHandler("invite-preview", async (admin, body) => {
  const code = String(body.code ?? "").trim();
  if (!/^[A-Za-z0-9]{8}$/.test(code)) throw new ApiError("INVITE_EXPIRED", 410);
  const { data, error } = await admin.rpc("invite_preview", { p_code: code });
  if (error) throw error;
  if (!data) throw new ApiError("INVITE_EXPIRED", 410);
  return data;
}));
