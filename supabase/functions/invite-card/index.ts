// 초대 카드 이미지 올리기. 초대를 만든 사람만, 자기 초대 코드에 JPEG 한 장(300KB 이하)을 올려요.
// 링크 미리보기(카카오톡, 인스타그램 DM, X 등)가 이 이미지를 써요.
import { ApiError, handler } from "../_shared/http.ts";

const MAX = 300_000;

Deno.serve(handler("invite-card", async ({ userId, admin, body }) => {
  const code = String(body.code ?? "").trim().toUpperCase();
  if (!/^[A-Z0-9]{8}$/.test(code)) throw new ApiError("BAD_REQUEST", 400, { field: "code" });
  const b64 = String(body.image_base64 ?? "");
  if (!b64 || b64.length > Math.ceil(MAX / 3) * 4 + 8) throw new ApiError("BAD_REQUEST", 400, { field: "image_base64" });
  let bytes: Uint8Array;
  try {
    bytes = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
  } catch {
    throw new ApiError("BAD_REQUEST", 400, { field: "image_base64" });
  }
  // JPEG만 받아요(파일 앞 3바이트 FF D8 FF)
  if (bytes.length > MAX || bytes[0] !== 0xff || bytes[1] !== 0xd8 || bytes[2] !== 0xff) {
    throw new ApiError("BAD_REQUEST", 400, { field: "image_base64" });
  }

  const { data: inv } = await admin.from("invites").select("inviter").eq("code", code).maybeSingle();
  if (!inv || inv.inviter !== userId) throw new ApiError("INVITE_EXPIRED", 410);

  const path = `${code}.jpg`;
  const { error } = await admin.storage.from("invite-cards").upload(path, bytes, { contentType: "image/jpeg", upsert: true });
  if (error) throw error;
  await admin.from("invites").update({ card_at: new Date().toISOString() }).eq("code", code);

  const { data } = admin.storage.from("invite-cards").getPublicUrl(path);
  return { url: data.publicUrl };
}, { limit: [60, 3600] }));
