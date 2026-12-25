// 보호자에게 보내는 동의 메일. 내용이 바뀌면 GUARDIAN_VERSION도 올려요.
import { Mail } from "./mail.ts";

const SITE = "https://meomchit.sortify.kr";

const FONT: Record<string, string> = {
  ko: "'Apple SD Gothic Neo','Malgun Gothic',sans-serif",
  ja: "'Hiragino Sans','Noto Sans JP','Yu Gothic',Meiryo,sans-serif",
};

type Part = { p: string } | { h: string } | { note: string } | { rows: [string, string][] } | { button: string; url: string } | { link: string; url: string };

const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]!));

/** 같은 내용을 글자 메일과 HTML 메일로 만들어요. */
function build(subject: string, parts: Part[], lang = "ko"): Mail {
  const text: string[] = [];
  const html: string[] = [];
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
        x.rows.map(([k, v]) => `<tr><td style="padding:10px 0 10px 16px;width:92px;vertical-align:top;color:#6b717c">${esc(k)}</td><td style="padding:10px 16px 10px 8px">${esc(v)}</td></tr>`).join("")}</table>`);
    } else if ("button" in x) {
      text.push(`${x.button}\n${x.url}`);
      html.push(`<p style="margin:0 0 16px"><a href="${esc(x.url)}" style="display:inline-block;padding:14px 24px;border-radius:12px;background:#2a3038;color:#ffffff;font-weight:700;text-decoration:none">${esc(x.button)}</a></p>`);
    } else {
      text.push(`${x.link}\n${x.url}`);
      html.push(`<p style="margin:0 0 8px;font-size:14px"><a href="${esc(x.url)}" style="color:#007aa3">${esc(x.link)}</a></p>`);
    }
  }
  return {
    subject,
    text: text.join("\n\n"),
    html: `<!DOCTYPE html><html lang="${lang}"><body style="margin:0;background:#ffffff"><div style="max-width:480px;margin:0 auto;padding:24px 20px;font-family:${FONT[lang]};font-size:15px;line-height:24px;color:#1a1c20;word-break:${lang === "ja" ? "normal" : "keep-all"}">${html.join("\n")}</div></body></html>`,
  };
}

const day = (iso: string, locale = "ko-KR") => new Intl.DateTimeFormat(locale, { timeZone: "Asia/Seoul", month: "long", day: "numeric" }).format(new Date(iso));

/** 할 일은 버튼 하나예요. 동의 내용은 버튼 아래에 짧게 적고, 누르면 나오는 화면에서 한 번 더 보여줘요. */
export const consentMail = (url: string, until: string): Mail => build("[멈칫] 자녀 가입에 동의해 주세요", [
  { h: "자녀가 멈칫에\n가입하고 싶어 해요" },
  { p: "휴대폰을 덜 쓰는 습관을 스스로 만드는 앱이에요. 만 14세 미만이라 보호자(법정대리인) 동의가 필요해요." },
  { button: "동의하러 가기", url },
  { rows: [
    ["받는 정보", "로그인 회원 번호, 닉네임, 기기 정보, 줄이기로 한 앱을 연 횟수"],
    ["쓰는 곳", "로그인, 알림, 가족이나 친구와 함께하기"],
    ["보관 기간", "탈퇴하면 30일 뒤에 지워요"],
    ["동의하지 않으면", "가입 없이 혼자 쓸 수 있어요"],
  ] },
  { note: `${day(until)}까지 답할 수 있어요. 동의한 뒤에도 이 버튼에서 언제든 취소할 수 있어요.` },
  { note: "모르는 메일이면 누르지 않아도 돼요. 답이 없으면 이메일 주소를 지워요." },
  { link: "개인정보처리방침 보기", url: `${SITE}/privacy/` },
]);

/** 일본판. 만 16세 미만부터 보호자가 동의해요. */
export const consentMailJa = (url: string, until: string): Mail => build("【Restnote】お子さまの登録に同意をお願いします", [
  { h: "お子さまがRestnoteに\n登録したいと言っています" },
  { p: "スマホを使いすぎない習慣を、自分でつくるためのアプリです。16歳未満の方の登録には、保護者（法定代理人）の同意をお願いしています。" },
  { button: "内容を確認して同意する", url },
  { rows: [
    ["受け取る情報", "ログインの会員番号、ニックネーム、端末情報、減らすと決めたアプリを開いた回数"],
    ["使いみち", "ログイン、通知、家族や友だちといっしょに使う機能"],
    ["保管期間", "退会から30日後に削除します"],
    ["情報を扱う国", "韓国、アメリカ"],
    ["同意しない場合", "登録しなくても、ひとりで使えます"],
  ] },
  { note: `${day(until, "ja-JP")}まで回答できます。同意したあとも、このボタンからいつでも取り消せます。` },
  { note: "心当たりのない場合は、何もしなくて大丈夫です。回答がなければ、メールアドレスは削除します。" },
  { link: "プライバシーポリシーを見る", url: `${SITE}/ja/privacy/` },
], "ja");
