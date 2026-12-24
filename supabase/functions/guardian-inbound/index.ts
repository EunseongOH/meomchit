// 보호자의 답장 받기(Resend 웹훅 email.received). "동의해요"라고 답장하면 동의가 끝나고, 완료 메일을 보내요.
// 메일을 못 보내면 오류로 답해요. Resend가 같은 답장을 다시 전해 주고, 두 번 처리해도 결과는 같아요.
import { ApiError, publicHandler } from "../_shared/http.ts";
import { guardianUrl, newToken, replyAddress, replyToken } from "../_shared/guardian.ts";
import { agreedMail, expiredMail, howToCancelMail, refusedMail, unclearMail } from "../_shared/guardian_mails.ts";
import { mailDryRun, readMail, sendMail, verifyWebhook } from "../_shared/mail.ts";
import { isAutomatic, readReply } from "../_shared/reply.ts";

type Event = { type?: string; data?: { email_id?: string; to?: string[]; received_for?: string[]; text?: string } };

Deno.serve(publicHandler("guardian-inbound", async (admin, body, req, raw) => {
  if (!await verifyWebhook(req.headers, raw, Deno.env.get("RESEND_WEBHOOK_SECRET") ?? "")) throw new ApiError("UNAUTHENTICATED", 401);
  const { type, data } = body as Event;
  if (type !== "email.received" || !data?.email_id) return {};
  const token = [...(data.to ?? []), ...(data.received_for ?? [])].map(replyToken).find(Boolean);
  if (!token) return {};

  const mail = mailDryRun() ? { text: data.text ?? "", headers: {} } : await readMail(data.email_id);
  if (isAutomatic(mail.headers)) return {};
  const agree = readReply(mail.text);
  const { data: r, error } = await admin.rpc("guardian_reply", { p_reply: token, p_agree: agree, p_manage: newToken() });
  if (error) throw error;

  // 답장 한 통에 메일은 한 번만 보내요.
  const send = (m: Parameters<typeof sendMail>[1], replyTo?: string) => sendMail(r.email, m, { replyTo, key: `${r.status}-${data.email_id}` });
  // 이미 동의한 뒤에 온 답장이면 r.manage가 처음 동의할 때 만든 링크예요.
  if (r.status === "agreed" && agree) await send(agreedMail(r.name, guardianUrl(`m/${r.manage}`)));
  if (r.status === "agreed" && agree === false) await send(howToCancelMail(guardianUrl(`m/${r.manage}`)));
  if (r.status === "refused") await send(refusedMail());
  if (r.status === "unclear") await send(unclearMail(replyAddress(token)), replyAddress(token));
  if (r.status === "expired") await send(expiredMail());
  return {};
}));
