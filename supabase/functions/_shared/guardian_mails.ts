// 보호자에게 보내는 메일 문구. 제목과 보낸 사람 이름에는 "동의"를 쓰지 않아요.
// 메일 앱이 답장에 제목을 붙여서, 동의한다는 답장과 헷갈릴 수 있어요.
import { Mail } from "./mail.ts";
import { REPLY_LINE } from "./reply.ts";

const PRIVACY = "https://meomchit.sortify.kr/privacy/";
const HOME = "https://meomchit.sortify.kr/";

type Part = { p: string } | { h: string } | { note: string } | { rows: [string, string][] } | { button: string; url: string } | { link: string; url: string };

const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]!));

/** 같은 내용을 글자 메일과 HTML 메일로 만들어요. mailto 버튼은 글자 메일에 넣지 않아요. */
function build(subject: string, parts: Part[], top?: string): Mail {
  const text: string[] = top ? [`── ${top} ──`] : [];
  const html: string[] = top ? [`<p style="margin:0 0 24px;font-size:12px;color:#6b717c">── ${top} ──</p>`] : [];
  for (const x of parts) {
    if ("p" in x) {
      text.push(x.p);
      html.push(`<p style="margin:0 0 16px">${esc(x.p).replace(/\n/g, "<br>")}</p>`);
    } else if ("h" in x) {
      text.push(x.h);
      html.push(`<h1 style="margin:0 0 12px;font-size:22px;line-height:30px">${esc(x.h).replace(/\n/g, "<br>")}</h1>`);
    } else if ("note" in x) {
      text.push(x.note);
      html.push(`<p style="margin:0 0 16px;font-size:13px;line-height:20px;color:#555d6d">${esc(x.note)}</p>`);
    } else if ("rows" in x) {
      text.push(x.rows.map(([k, v]) => `${k}: ${v}`).join("\n"));
      html.push(`<table style="width:100%;margin:0 0 16px;border-collapse:collapse;background:#f7f8f9;border-radius:12px;font-size:14px;line-height:21px">${
        x.rows.map(([k, v]) => `<tr><td style="padding:10px 0 10px 16px;width:76px;vertical-align:top;color:#6b717c">${esc(k)}</td><td style="padding:10px 16px 10px 8px">${esc(v)}</td></tr>`).join("")}</table>`);
    } else if ("button" in x) {
      if (!x.url.startsWith("mailto:")) text.push(`${x.button}\n${x.url}`);
      html.push(`<p style="margin:0 0 16px"><a href="${esc(x.url)}" style="display:inline-block;padding:14px 24px;border-radius:12px;background:#2a3038;color:#ffffff;font-weight:700;text-decoration:none">${esc(x.button)}</a></p>`);
    } else {
      text.push(`${x.link}\n${x.url}`);
      html.push(`<p style="margin:0 0 8px;font-size:14px"><a href="${esc(x.url)}" style="color:#007aa3">${esc(x.link)}</a></p>`);
    }
  }
  return {
    subject,
    text: text.join("\n\n"),
    html: `<!DOCTYPE html><html lang="ko"><body style="margin:0;background:#ffffff"><div style="max-width:480px;margin:0 auto;padding:24px 20px;font-family:'Apple SD Gothic Neo','Malgun Gothic',sans-serif;font-size:15px;line-height:24px;color:#1a1c20;word-break:keep-all">${html.join("\n")}</div></body></html>`,
  };
}

const day = (iso: string) => new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", month: "long", day: "numeric" }).format(new Date(iso));
const replyButton = (reply: string): Part => ({
  button: "“동의해요”라고 답장하기",
  url: `mailto:${reply}?subject=${encodeURIComponent("멈칫 자녀 가입")}&body=${encodeURIComponent("동의해요")}`,
});

/** 동의 내용을 적은 메일. 내용이 바뀌면 GUARDIAN_VERSION도 올려요. */
export const consentMail = (name: string, reply: string, until: string): Mail => build("[멈칫] 자녀 가입을 확인해 주세요", [
  { h: `${name}님, 자녀가 멈칫에\n가입하고 싶어 해요` },
  { p: "멈칫은 휴대폰을 덜 쓰는 습관을 스스로 만드는 앱이에요. 만 14세 미만이 가입하려면 법에 따라 보호자(법정대리인)의 동의가 필요해요." },
  { p: `아래 내용을 읽고 동의하면 이 메일에 “동의해요”라고 답장해 주세요. ${day(until)}까지 답장할 수 있어요.` },
  replyButton(reply),
  { rows: [
    ["받는 정보", "로그인 회원 번호, 닉네임, 기기 정보, 줄이기로 한 앱을 연 횟수"],
    ["쓰는 곳", "로그인, 알림, 가족이나 친구와 함께하기"],
    ["보관", "탈퇴하면 30일 뒤에 지워요"],
  ] },
  { p: "동의하지 않아도 자녀는 가입 없이 혼자 쓸 수 있어요. 동의하지 않으려면 “동의하지 않아요”라고 답장해 주세요. 동의한 뒤에도 언제든 취소할 수 있어요." },
  { link: "멈칫이 어떤 앱인지 보기", url: HOME },
  { link: "개인정보처리방침 전체 보기", url: PRIVACY },
  { note: "모르는 메일이라면 답장하지 않아도 돼요. 답장이 없으면 입력된 이름과 이메일 주소를 지워요." },
], REPLY_LINE);

export const agreedMail = (name: string, manage: string): Mail => build("[멈칫] 이제 자녀가 가입할 수 있어요", [
  { h: `${name}님의 동의를 확인했어요` },
  { p: "자녀가 멈칫 앱을 열면 바로 가입할 수 있어요." },
  { p: "동의한 내용은 아래에서 언제든 다시 보거나 취소할 수 있어요. 취소하면 자녀의 계정과 기록을 바로 지워요." },
  { button: "동의 내용 보기, 취소하기", url: manage },
  { note: "이 링크로 동의를 취소할 수 있으니 다른 사람에게 보내지 마세요. 궁금한 점은 개인정보처리방침에 있는 이메일로 물어봐 주세요." },
  { link: "개인정보처리방침", url: PRIVACY },
]);

/** 동의한 뒤에 동의하지 않는다고 다시 답장했을 때. 되돌릴 수 없는 일이라 링크에서 한 번 더 확인해요. */
export const howToCancelMail = (manage: string): Mail => build("[멈칫] 취소하려면 한 번 더 확인해 주세요", [
  { h: "앞서 보낸 답장으로 이미 동의하셨어요" },
  { p: "동의를 취소하려면 아래에서 한 번 더 확인해 주세요. 취소하면 자녀의 계정과 기록을 바로 지우고, 되돌릴 수 없어요." },
  { button: "동의 취소하러 가기", url: manage },
]);

export const refusedMail = (): Mail => build("[멈칫] 동의하지 않는다고 전했어요", [
  { h: "동의하지 않는다고 전했어요" },
  { p: "자녀는 지금처럼 가입 없이 혼자 쓸 수 있어요. 입력한 이름과 이메일 주소는 지웠어요." },
  { p: "마음이 바뀌면 자녀에게 다시 부탁해 달라고 해 주세요." },
]);

export const unclearMail = (reply: string): Mail => build("[멈칫] 답장을 한 번 더 확인해 주세요", [
  { h: "답장에서 동의하는지 알 수 없었어요" },
  { p: "자녀의 가입에 동의하면 “동의해요”, 동의하지 않으면 “동의하지 않아요”라고만 적어서 답장해 주세요." },
  replyButton(reply),
  { link: "개인정보처리방침 전체 보기", url: PRIVACY },
], REPLY_LINE);

export const expiredMail = (): Mail => build("[멈칫] 답장할 수 있는 기간이 지났어요", [
  { h: "답장할 수 있는 기간이 지났어요" },
  { p: "자녀에게 새 링크를 보내 달라고 해 주세요. 새 링크에서 다시 동의할 수 있어요." },
]);
