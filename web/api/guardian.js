// 보호자 동의 페이지.
// /g/{code}: 자녀가 보낸 링크. 멈칫이 어떤 앱인지 먼저 알려 주고, 이메일, 메일 확인 기다리기, 완료 순서로 이어져요. 한 화면에서 할 일은 하나예요.
// 동의는 메일의 버튼으로 끝나서, 기다리는 동안 동의했는지 확인해요.
// /g/m/{token}: 동의 메일의 버튼. 여기서 동의 내용을 보고 동의하고, 나중에 동의한 내용을 다시 보거나 취소해요.
// 누르는 동작(POST)도 이 함수가 받아서 서버(Edge Function)에 전해요. 주소가 곧 열쇠라서 어디에도 저장하거나 남기지 않아요.

const crypto = require("crypto");

const SUPABASE_URL = "https://ezfqlvighxeqpioqgyar.supabase.co";
const ANON_KEY = "sb_publishable_reZv0MxcXjwHC2oOeC4gzg_o2D0sSxk"; // 공개 값(앱에도 들어 있어요)
const HOST = "meomchit.sortify.kr";
const KEY = /^[0-9a-f]{32}$/;

const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

/** { ok, data } 또는 { ok: false, code } */
async function call(fn, body) {
  try {
    const r = await fetch(`${SUPABASE_URL}/functions/v1/${fn}`, {
      method: "POST",
      headers: {
        "content-type": "application/json", apikey: ANON_KEY, authorization: `Bearer ${ANON_KEY}`,
        "x-request-id": crypto.randomUUID(),
      },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(15000),
    });
    const data = await r.json().catch(() => ({}));
    return r.ok ? { ok: true, data } : { ok: false, code: (data.error && data.error.code) || "INTERNAL", field: data.error && data.error.field };
  } catch {
    return { ok: false, code: "OFFLINE" };
  }
}

// 일본판 문구. 화면에 쓰는 한국어 문구가 열쇠예요. 한국어 문구를 고치면 여기도 같이 고쳐요.
const JA = {
  "받는 정보": "受け取る情報",
  "로그인 회원 번호, 닉네임, 기기 정보, 줄이기로 한 앱을 연 횟수": "ログインの会員番号、ニックネーム、端末情報、減らすと決めたアプリを開いた回数",
  "쓰는 곳": "使いみち",
  "로그인, 알림, 가족이나 친구와 함께하기": "ログイン、通知、家族や友だちといっしょに使う機能",
  "보관 기간": "保管期間",
  "탈퇴하면 30일 뒤에 지워요": "退会から30日後に削除します",
  "친구가 자녀의 기록을 볼 수 있나요?": "友だちは子どもの記録を見られますか？",
  "개인정보처리방침 보기": "プライバシーポリシーを見る",
  "친구는 자녀가 함께 줄이기로 한 앱의 기록만 볼 수 있어요": "友だちに見えるのは、いっしょに減らすアプリの記録だけです",
  "초대를 받아 자녀와 함께 참여한 사람에게만 보여요.": "招待を通じて、お子さまといっしょに参加した人にだけ見えます。",
  "볼 수 있어요": "見える",
  "닉네임, 함께 줄이는 앱을 연 횟수": "ニックネーム、いっしょに減らすアプリを開いた回数",
  "볼 수 없어요": "見えない",
  "다른 앱 기록, 사용 시간, 화면 내용, 대화": "ほかのアプリの記録、使用時間、画面の内容、会話",
  "할 수 없어요": "できない",
  "자녀 휴대폰을 잠그거나 조작하기": "お子さまのスマホをロックしたり操作したりすること",
  "확인했어요": "確認しました",
  "동의가 끝났어요": "同意が完了しました",
  "이제 자녀가 멈칫에 가입할 수 있어요": "お子さまがRestnoteに登録できるようになりました",
  "받은 메일에서 언제든 취소할 수 있어요": "届いたメールからいつでも取り消せます",
  "자녀에게 알려주기": "お子さまに知らせる",
  "멈칫 더 알아보기": "Restnoteについてもっと見る",
  "동의하지 않는다고 전했어요": "同意しないと伝えました",
  "자녀는 지금처럼 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀에게 다시 부탁해 달라고 해 주세요.": "お子さまは、登録しなくてもひとりで使えます。気が変わったら、もう一度お願いを送るようお子さまに伝えてください。",
  "동의하지 않을까요?": "同意しませんか？",
  "자녀는 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀가 다시 부탁할 수 있어요.": "お子さまは、登録しなくてもひとりで使えます。あとからもう一度お願いを送ることもできます。",
  "동의하지 않을게요": "同意しない",
  "다시 볼게요": "戻る",
  "멈칫 알아보기": "Restnoteについて見る",
  "자녀가 멈칫을<br>쓰고 싶어 해요": "お子さまがRestnoteを<br>使いたいと言っています",
  "휴대폰을 덜 쓰는 습관을 스스로 만드는 앱이에요": "スマホを使いすぎない習慣を、自分でつくるアプリです",
  "화면 내용이나 대화는 읽지 않아요": "画面の内容や会話は読み取りません",
  "초대받은 사람끼리만 함께해요": "招待した人とだけいっしょに使います",
  "동의는 언제든 취소할 수 있어요": "同意はいつでも取り消せます",
  "멈칫은 어떻게 도와주나요?": "Restnoteはどう役立ちますか？",
  "동의하러 가기": "同意の手続きへ",
  "동의 메일을 받을<br>이메일을 알려 주세요": "同意メールの送り先を<br>入力してください",
  "보호자 이메일": "保護者のメールアドレス",
  "동의를 확인하는 데만 쓰고, 광고는 보내지 않아요": "同意の確認だけに使います。広告は送りません",
  "메일 받기": "メールを受け取る",
  "메일을 보냈어요": "メールを送りました",
  "메일함에서 이 메일을 열어 주세요": "受信箱で次のメールを開いてください",
  "자녀 가입에 동의해 주세요": "お子さまの登録に同意をお願いします",
  "메일이 안 왔어요": "メールが届かない",
  "이렇게 도와줘요": "こんなふうに役立ちます",
  "앱을 열기 전에 잠시 멈춰요": "アプリを開く前に、ひと呼吸",
  "줄이고 싶은 앱을 열면 한 번 더 생각할 시간을 줘요.": "減らしたいアプリを開くと、もう一度考える時間ができます。",
  "목표를 스스로 정해요": "目標は自分で決める",
  "억지로 막는 대신, 직접 정한 약속을 지키게 도와요.": "無理に止めるのではなく、自分で決めた約束を守れるように手伝います。",
  "가족, 친구와 같이 줄여요": "家族や友だちといっしょに減らす",
  "같은 앱을 얼마나 덜 열었는지 보면서 응원해요.": "同じアプリをどれだけ開かずにいられたかを見ながら、応援しあえます。",
  "스팸함도 확인해 주세요": "迷惑メールも確認してください",
  "그래도 없으면 다시 보내드릴게요.": "それでも見つからなければ、もう一度送ります。",
  "메일 다시 받기": "メールをもう一度受け取る",
  "다른 이메일로 받기": "別のアドレスで受け取る",
  "자녀의 멈칫 가입에<br>동의할까요?": "お子さまのRestnote登録に<br>同意しますか？",
  "동의하지 않으면": "同意しない場合",
  "가입 없이 혼자 쓸 수 있어요": "登録しなくても、ひとりで使えます",
  "이름, 전화번호, 화면 내용, 대화는 받지 않아요": "名前、電話番号、画面の内容、会話は受け取りません",
  "보호자(법정대리인)로서 동의해요": "保護者（法定代理人）として同意します",
  "동의하기": "同意する",
  "자녀의 멈칫 가입에 동의했어요": "お子さまのRestnote登録に同意しています",
  "자녀가 가입해서 쓰고 있어요": "お子さまは登録して使っています",
  "자녀가 아직 가입하지 않았어요": "お子さまはまだ登録していません",
  "동의한 날": "同意した日",
  "동의 취소하기": "同意を取り消す",
  "동의를 취소했어요": "同意を取り消しました",
  "멈칫에 저장된 자녀의 계정과 기록, 보호자 정보를 지웠어요.": "Restnoteに保存されていたお子さまのアカウントと記録、保護者の情報を削除しました。",
  "동의를 취소할까요?": "同意を取り消しますか？",
  "자녀의 계정과 함께한 기록을 바로 지우고, 되돌릴 수 없어요. 자녀 휴대폰에서 혼자 쓰는 기능은 그대로 쓸 수 있어요.": "お子さまのアカウントといっしょに使った記録をすぐに削除します。元には戻せません。ひとりで使う機能は、お子さまのスマホでそのまま使えます。",
  "그대로 둘게요": "取り消さない",
  "이미 동의했어요": "すでに同意しています",
  "자녀가 앱에서 바로 가입할 수 있어요. 동의한 내용은 받은 메일의 버튼에서 볼 수 있어요.": "お子さまはアプリからすぐに登録できます。同意の内容は、届いたメールのボタンから確認できます。",
  "이미 답한 부탁이에요": "すでに回答したお願いです",
  "마음이 바뀌었다면 자녀에게 새 링크를 보내 달라고 해 주세요.": "気が変わった場合は、新しいリンクを送るようお子さまに伝えてください。",
  "동의를 취소한 부탁이에요": "同意を取り消したお願いです",
  "다시 동의하려면 자녀에게 새 링크를 보내 달라고 해 주세요.": "もう一度同意するには、新しいリンクを送るようお子さまに伝えてください。",
  "기간이 지난 링크예요": "期限が切れたリンクです",
  "자녀에게 새 링크를 보내 달라고 해 주세요.": "新しいリンクを送るようお子さまに伝えてください。",
  "이미 답했거나 기간이 지난 링크예요": "すでに回答したか、期限が切れたリンクです",
  "보호자 동의는 아직 준비 중이에요. 자녀는 가입 없이 혼자 쓸 수 있어요.": "保護者の同意はまだ準備中です。お子さまは、登録しなくてもひとりで使えます。",
  "이 이메일로는 오늘 메일을 더 보낼 수 없어요. 내일 다시 해 주세요.": "このアドレスには、今日はこれ以上送れません。明日もう一度お試しください。",
  "오늘은 동의 메일을 더 보낼 수 없어요. 내일 이 링크를 다시 열어 주세요.": "今日はこれ以上メールを送れません。明日このリンクをもう一度開いてください。",
  "메일을 보내지 못했어요. 주소를 확인하고 다시 해 주세요.": "メールを送れませんでした。アドレスを確認して、もう一度お試しください。",
  "이메일을 다시 확인해 주세요": "メールアドレスを確認してください",
  "잠시 뒤 다시 해 주세요": "しばらくしてからもう一度お試しください",
  "인터넷에 연결되면 다시 해 주세요": "インターネットに接続してから、もう一度お試しください",
  "메일을 다시 보냈어요": "メールをもう一度送りました",
  "멈칫 가입에 동의했어. 앱을 열면 바로 가입할 수 있어.": "Restnoteの登録に同意したよ。アプリを開くとすぐに登録できるよ。",
  "보낼 말을 복사했어요": "メッセージをコピーしました",
  "자녀가 보호자 동의를 부탁했어요": "お子さまから同意のお願いが届きました",
  "멈칫은 휴대폰을 덜 쓰는 습관을 돕는 앱이에요. 만 14세 미만은 가입할 때 보호자 동의가 필요해요.": "Restnoteは、スマホを使いすぎない習慣づくりを助けるアプリです。16歳未満の方の登録には、保護者の同意が必要です。",
  "보호자 동의 내용 | 멈칫": "保護者の同意の内容 | Restnote",
  "보호자 동의 | 멈칫": "保護者の同意 | Restnote",
  "뒤로": "戻る",
  "멈칫": "Restnote",
  "확인": "OK",
  "열기": "を開く",
  "더 볼 내용이 없어요": "表示できる内容がありません",
  "이미 답했거나 답할 수 있는 기간이 지났어요. 다시 동의하려면 자녀에게 새 링크를 보내 달라고 해 주세요.": "すでに回答したか、回答の期限が過ぎています。もう一度同意するには、新しいリンクを送るようお子さまに伝えてください。",
  "열 수 없는 링크예요": "開けないリンクです",
  "주소가 잘렸거나 이미 지워진 링크예요. 자녀에게 새 링크를 보내 달라고 해 주세요.": "アドレスが途中で切れているか、すでに削除されたリンクです。新しいリンクを送るようお子さまに伝えてください。",
  "지금은 열 수 없어요": "いまは開けません",
  "잠시 뒤에 이 링크를 다시 열어 주세요.": "しばらくしてから、このリンクをもう一度開いてください。",
};

/** 문구를 그 언어로 바꾸는 함수. lang과 소개 페이지 주소(home)도 같이 들고 있어요. */
function texts(lang) {
  const ja = lang === "ja";
  const t = (ko) => (ja ? JA[ko] || ko : ko);
  return Object.assign(t, { lang: ja ? "ja" : "ko", home: ja ? "/ja/" : "/" });
}

// 여러 화면에서 같이 쓰는 조각

// 동의하기 전에 꼭 알아야 하는 내용. 바뀌면 GUARDIAN_VERSION과 동의 메일(guardian_mails.ts)도 같이 고쳐요.
const infoBox = (t, more = "") => `<dl class="info">
  <div><dt>${t("받는 정보")}</dt><dd>${t("로그인 회원 번호, 닉네임, 기기 정보, 줄이기로 한 앱을 연 횟수")}</dd></div>
  <div><dt>${t("쓰는 곳")}</dt><dd>${t("로그인, 알림, 가족이나 친구와 함께하기")}</dd></div>
  <div><dt>${t("보관 기간")}</dt><dd>${t("탈퇴하면 30일 뒤에 지워요")}</dd></div>${t.lang === "ja" ? `
  <div><dt>情報を扱う国</dt><dd>韓国、アメリカ</dd></div>` : ""}${more}
</dl>`;

const links = (t) => `<button class="link" data-open="see">${t("친구가 자녀의 기록을 볼 수 있나요?")}</button>
<a class="link" href="${t.home}privacy/" target="_blank" rel="noopener">${t("개인정보처리방침 보기")}</a>`;

const seeSheet = (t) => `<dialog id="see" aria-labelledby="see-t">
  <h2 id="see-t">${t("친구는 자녀가 함께 줄이기로 한 앱의 기록만 볼 수 있어요")}</h2>
  <p>${t("초대를 받아 자녀와 함께 참여한 사람에게만 보여요.")}</p>
  <dl class="see">
    <div><dt>${t("볼 수 있어요")}</dt><dd>${t("닉네임, 함께 줄이는 앱을 연 횟수")}</dd></div>
    <div><dt>${t("볼 수 없어요")}</dt><dd>${t("다른 앱 기록, 사용 시간, 화면 내용, 대화")}</dd></div>
    <div><dt>${t("할 수 없어요")}</dt><dd>${t("자녀 휴대폰을 잠그거나 조작하기")}</dd></div>
  </dl>
  <button class="btn" data-close>${t("확인했어요")}</button>
</dialog>`;

// 동의한 뒤와 동의하지 않은 뒤. 부탁 링크와 메일의 버튼이 같이 써요.
const ends = (t) => `<section class="step center" id="done" hidden>
  <main><img class="face" src="/img/shimi-cheer.webp" alt="" width="160" height="160"><h1>${t("동의가 끝났어요")}</h1>
    <p class="sub">${t("이제 자녀가 멈칫에 가입할 수 있어요")}</p>
    <p class="hint">${t("받은 메일에서 언제든 취소할 수 있어요")}</p></main>
  <footer><button class="btn" id="tell">${t("자녀에게 알려주기")}</button><a class="ghost" href="${t.home}">${t("멈칫 더 알아보기")}</a></footer>
</section>
<section class="step center" id="refused" hidden>
  <main><img class="face" src="/img/shimi-calm.webp" alt="" width="160" height="160"><h1>${t("동의하지 않는다고 전했어요")}</h1>
    <p class="sub">${t("자녀는 지금처럼 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀에게 다시 부탁해 달라고 해 주세요.")}</p></main>
  <footer><a class="ghost" href="${t.home}">${t("멈칫 더 알아보기")}</a></footer>
</section>`;

const refuseSheet = (t) => `<dialog id="refuse" aria-labelledby="refuse-t">
  <h2 id="refuse-t">${t("동의하지 않을까요?")}</h2>
  <p>${t("자녀는 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀가 다시 부탁할 수 있어요.")}</p>
  <p class="error" role="alert"></p>
  <button class="btn" id="refuse-ok">${t("동의하지 않을게요")}</button><button class="ghost" data-close>${t("다시 볼게요")}</button>
</dialog>`;

const message = (t, title, body, mood = "calm", button = `<a class="btn" href="${t.home}">${t("멈칫 알아보기")}</a>`) => `<section class="step center">
  <main><img class="face" src="/img/shimi-${mood}.webp" alt="" width="160" height="160"><h1>${title}</h1><p class="sub">${body}</p></main>
  <footer>${button}</footer>
</section>`;

/** hint가 있으면 이미 동의 메일을 보냈어요. 메일 확인을 기다리는 화면부터 보여줘요. */
function askPage(t, hint) {
  return `<section class="step" id="intro"${hint ? " hidden" : ""}>
  <main>
    <div class="brand">${t("멈칫")}</div>
    <img class="face small" src="/img/shimi-cheer.webp" alt="" width="112" height="112">
    <h1>${t("자녀가 멈칫을<br>쓰고 싶어 해요")}</h1>
    <p class="sub">${t("휴대폰을 덜 쓰는 습관을 스스로 만드는 앱이에요")}</p>
    <ul class="safe">
      <li>${t("화면 내용이나 대화는 읽지 않아요")}</li>
      <li>${t("초대받은 사람끼리만 함께해요")}</li>
      <li>${t("동의는 언제든 취소할 수 있어요")}</li>
    </ul>
    <button class="link" data-open="how">${t("멈칫은 어떻게 도와주나요?")}</button>
  </main>
  <footer><button class="btn" data-go="email">${t("동의하러 가기")}</button><button class="ghost" data-open="refuse">${t("동의하지 않을게요")}</button></footer>
</section>
<section class="step" id="email" hidden>
  <main>
    <button class="back" data-go="intro" aria-label="${t("뒤로")}"></button>
    <h1>${t("동의 메일을 받을<br>이메일을 알려 주세요")}</h1>
    <form id="form" novalidate>
      <label class="field"><span>${t("보호자 이메일")}</span><input id="mail" type="email" inputmode="email" autocomplete="email" autocapitalize="none" maxlength="254" placeholder="name@example.com" required></label>
      <div class="chips" hidden>${(t.lang === "ja" ? ["@gmail.com", "@yahoo.co.jp", "@icloud.com"] : ["@naver.com", "@gmail.com", "@daum.net"]).map((x) => `<button type="button">${x}</button>`).join("")}</div>
    </form>
    <p class="hint">${t("동의를 확인하는 데만 쓰고, 광고는 보내지 않아요")}</p>
    <p class="error" role="alert"></p>
  </main>
  <footer><button class="btn" form="form" id="send" disabled>${t("메일 받기")}</button></footer>
</section>
<section class="step center" id="wait"${hint ? "" : " hidden"}>
  <main>
    <h1>${t("메일을 보냈어요")}</h1>
    <p class="sub"><b id="to">${esc(hint)}</b><br>${t("메일함에서 이 메일을 열어 주세요")}</p>
    <div class="mail"><img src="/img/shimi-calm.webp" alt="" width="44" height="44"><div><b>${t("멈칫")}</b><span>${t("자녀 가입에 동의해 주세요")}</span></div></div>
    <p class="note" role="status"></p>
  </main>
  <footer><a class="btn" id="inbox" target="_blank" rel="noopener" hidden></a><button class="ghost" data-open="lost">${t("메일이 안 왔어요")}</button></footer>
</section>
<dialog id="how" aria-labelledby="how-t">
  <h2 id="how-t">${t("이렇게 도와줘요")}</h2>
  <ol class="how">
    <li><b>${t("앱을 열기 전에 잠시 멈춰요")}</b><span>${t("줄이고 싶은 앱을 열면 한 번 더 생각할 시간을 줘요.")}</span></li>
    <li><b>${t("목표를 스스로 정해요")}</b><span>${t("억지로 막는 대신, 직접 정한 약속을 지키게 도와요.")}</span></li>
    <li><b>${t("가족, 친구와 같이 줄여요")}</b><span>${t("같은 앱을 얼마나 덜 열었는지 보면서 응원해요.")}</span></li>
  </ol>
  <button class="btn" data-close>${t("확인했어요")}</button>
</dialog>
<dialog id="lost" aria-labelledby="lost-t">
  <h2 id="lost-t">${t("스팸함도 확인해 주세요")}</h2>
  <p>${t("그래도 없으면 다시 보내드릴게요.")}</p>
  <p class="error" role="alert"></p>
  <button class="btn" id="again">${t("메일 다시 받기")}</button><button class="ghost" data-go="email">${t("다른 이메일로 받기")}</button>
</dialog>
${ends(t)}
${seeSheet(t)}
${refuseSheet(t)}`;
}

/** 메일의 버튼을 누르면 나오는 화면. 메일 앱이 링크를 미리 열어 볼 수 있어서, 동의는 이 화면에서 눌러야 끝나요. */
const decidePage = (t) => `<section class="step" id="decide">
  <main>
    <div class="brand">${t("멈칫")}</div>
    <h1>${t("자녀의 멈칫 가입에<br>동의할까요?")}</h1>
    ${infoBox(t, `
  <div><dt>${t("동의하지 않으면")}</dt><dd>${t("가입 없이 혼자 쓸 수 있어요")}</dd></div>`)}
    <p class="never">${t("이름, 전화번호, 화면 내용, 대화는 받지 않아요")}</p>
    ${links(t)}
    <p class="error" role="alert"></p>
  </main>
  <footer><p class="as">${t("보호자(법정대리인)로서 동의해요")}</p><button class="btn" id="agree">${t("동의하기")}</button><button class="ghost" data-open="refuse">${t("동의하지 않을게요")}</button></footer>
</section>
${ends(t)}
${seeSheet(t)}
${refuseSheet(t)}`;

function managePage(t, d) {
  const day = new Intl.DateTimeFormat(t.lang === "ja" ? "ja-JP" : "ko-KR", { timeZone: "Asia/Seoul", year: "numeric", month: "long", day: "numeric" }).format(new Date(d.agreed_at));
  return `<section class="step" id="manage">
  <main>
    <div class="brand">${t("멈칫")}</div>
    <h1>${t("자녀의 멈칫 가입에 동의했어요")}</h1>
    <p class="sub">${d.joined ? t("자녀가 가입해서 쓰고 있어요") : t("자녀가 아직 가입하지 않았어요")}</p>
    <dl class="facts">
      <div><dt>${t("동의한 날")}</dt><dd>${esc(day)}</dd></div>
      <div><dt>${t("보호자 이메일")}</dt><dd>${esc(d.email)}</dd></div>
    </dl>
    ${infoBox(t)}
    ${links(t)}
  </main>
  <footer><button class="ghost critical" data-open="cancel">${t("동의 취소하기")}</button></footer>
</section>
<section class="step center" id="canceled" hidden>
  <main><img class="face" src="/img/shimi-calm.webp" alt="" width="160" height="160"><h1>${t("동의를 취소했어요")}</h1>
    <p class="sub">${t("멈칫에 저장된 자녀의 계정과 기록, 보호자 정보를 지웠어요.")}</p></main>
  <footer><a class="btn" href="${t.home}">${t("확인")}</a></footer>
</section>
${seeSheet(t)}
<dialog id="cancel" aria-labelledby="cancel-t">
  <h2 id="cancel-t">${t("동의를 취소할까요?")}</h2>
  <p>${t("자녀의 계정과 함께한 기록을 바로 지우고, 되돌릴 수 없어요. 자녀 휴대폰에서 혼자 쓰는 기능은 그대로 쓸 수 있어요.")}</p>
  <p class="error" role="alert"></p>
  <button class="btn critical" id="cancel-ok">${t("동의 취소하기")}</button><button class="ghost" data-close>${t("그대로 둘게요")}</button>
</dialog>`;
}

const HELP = {
  agreed: ["이미 동의했어요", "자녀가 앱에서 바로 가입할 수 있어요. 동의한 내용은 받은 메일의 버튼에서 볼 수 있어요.", "cheer"],
  refused: ["이미 답한 부탁이에요", "마음이 바뀌었다면 자녀에게 새 링크를 보내 달라고 해 주세요."],
  canceled: ["동의를 취소한 부탁이에요", "다시 동의하려면 자녀에게 새 링크를 보내 달라고 해 주세요."],
  expired: ["기간이 지난 링크예요", "자녀에게 새 링크를 보내 달라고 해 주세요."],
  closed: ["열 수 없는 링크예요", "주소가 잘렸거나 이미 지워진 링크예요. 자녀에게 새 링크를 보내 달라고 해 주세요."],
  managed: ["더 볼 내용이 없어요", "이미 답했거나 답할 수 있는 기간이 지났어요. 다시 동의하려면 자녀에게 새 링크를 보내 달라고 해 주세요."],
  busy: ["지금은 열 수 없어요", "잠시 뒤에 이 링크를 다시 열어 주세요."],
};

const script = (t) => `(() => {
  const $ = (s, el = document) => el.querySelector(s);
  const errors = {
    GUARDIAN_CLOSED: "${t("이미 답했거나 기간이 지난 링크예요")}",
    GUARDIAN_NOT_READY: "${t("보호자 동의는 아직 준비 중이에요. 자녀는 가입 없이 혼자 쓸 수 있어요.")}",
    MAIL_LIMIT: "${t("이 이메일로는 오늘 메일을 더 보낼 수 없어요. 내일 다시 해 주세요.")}",
    MAIL_BUSY: "${t("오늘은 동의 메일을 더 보낼 수 없어요. 내일 이 링크를 다시 열어 주세요.")}",
    MAIL_FAILED: "${t("메일을 보내지 못했어요. 주소를 확인하고 다시 해 주세요.")}",
    BAD_REQUEST: "${t("이메일을 다시 확인해 주세요")}",
  };
  const show = (id) => {
    document.querySelectorAll(".step").forEach((s) => { s.hidden = s.id !== id; });
    document.querySelectorAll("dialog[open]").forEach((d) => d.close());
    scrollTo(0, 0);
  };
  const steps = ["intro", "email", "wait"];
  const first = $("#wait") && !$("#wait").hidden ? "wait" : "intro";
  // 휴대폰의 뒤로 가기도 앞 단계로 가요.
  const go = (id) => { if (steps.indexOf(id) > steps.indexOf(history.state || first)) history.pushState(id, ""); else history.replaceState(id, ""); show(id); if (id === "email") $("#mail").focus(); };
  addEventListener("popstate", (e) => { if (!finished && $("#intro")) show(e.state || first); });
  let finished = false;
  const post = async (body) => (await fetch(location.pathname, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(body) })).json();
  document.addEventListener("click", (e) => {
    const t = e.target.closest("[data-go],[data-open],[data-close]");
    if (e.target.nodeName === "DIALOG") return e.target.close();
    if (!t) return;
    if (t.dataset.go) go(t.dataset.go);
    if (t.dataset.open) $("#" + t.dataset.open).showModal();
    if ("close" in t.dataset) t.closest("dialog").close();
  });
  const finish = (id) => () => { finished = true; show(id); };
  async function send(button, body, next) {
    const area = button.closest("dialog, .step");
    const error = $(".error", area);
    error.textContent = "";
    button.disabled = true;
    button.classList.add("busy");
    try {
      const d = await post(body);
      if (d.ok) next(d);
      else error.textContent = errors[d.code] || "${t("잠시 뒤 다시 해 주세요")}";
    } catch { error.textContent = "${t("인터넷에 연결되면 다시 해 주세요")}"; }
    button.disabled = false;
    button.classList.remove("busy");
  }
  if ($("#intro")) {
    const mail = $("#mail"), button = $("#send"), chips = $(".chips");
    const ok = () => /^[^\\s@]+@[^\\s@]+\\.[a-zA-Z]{2,}$/.test(mail.value.trim());
    // 아이디만 적었으면 많이 쓰는 주소를 한 번에 붙일 수 있게 해요.
    const check = () => { const v = mail.value.trim(); button.disabled = !ok(); chips.hidden = !v || (v.includes("@") && !v.endsWith("@")); };
    chips.addEventListener("click", (e) => { if (e.target.nodeName !== "BUTTON") return; mail.value = mail.value.trim().replace(/@$/, "") + e.target.textContent; check(); button.focus(); });
    mail.addEventListener("input", check);
    // 많이 쓰는 메일은 메일함을 바로 열 수 있게 해요.
    const boxes = { "naver.com": ["네이버 메일", "https://mail.naver.com"], "gmail.com": ["Gmail", "https://mail.google.com"], "daum.net": ["다음 메일", "https://mail.daum.net"], "hanmail.net": ["다음 메일", "https://mail.daum.net"], "yahoo.co.jp": ["Yahoo!メール", "https://mail.yahoo.co.jp"], "icloud.com": ["iCloudメール", "https://www.icloud.com/mail"], "kakao.com": ["카카오메일", "https://mail.kakao.com"], "nate.com": ["네이트 메일", "https://mail.nate.com"] };
    const box = () => {
      const b = boxes[$("#to").textContent.split("@")[1]], a = $("#inbox");
      a.hidden = !b;
      if (b) { a.textContent = b[0] + "${t.lang === "ja" ? "" : " "}${t("열기")}"; a.href = b[1]; }
    };
    box();
    $("#form").addEventListener("submit", (e) => {
      e.preventDefault();
      if (ok() && !button.classList.contains("busy")) send(button, { agree: true, email: mail.value.trim() }, () => { $("#to").textContent = mail.value.trim(); $("#wait .note").textContent = ""; box(); go("wait"); watch(); });
    });
    $("#again").addEventListener("click", (e) => { send(e.target, { agree: true, resend: true }, () => { $("#lost").close(); $("#wait .note").textContent = "${t("메일을 다시 보냈어요")}"; }); });
    // 메일에서 동의했는지 확인해요. 화면이 보일 때만 확인하고 점점 뜸해져요.
    let timer, gap;
    const look = async () => {
      if (finished || document.hidden || $("#wait").hidden) return;
      try {
        const d = await post({ action: "status" });
        if (d.ok && d.status === "agreed") return finish("done")();
        if (d.ok && d.status === "refused") return finish("refused")();
        if (d.ok && d.status !== "pending") return location.reload();
      } catch {}
      timer = setTimeout(look, gap = Math.min(gap * 1.5, 60000));
    };
    const watch = () => { clearTimeout(timer); gap = 4000; timer = setTimeout(look, gap); };
    document.addEventListener("visibilitychange", () => { if (!document.hidden) { clearTimeout(timer); gap = 4000; look(); } });
    if (first === "wait") watch();
  }
  // 부탁 링크에서는 부탁을 거절하고, 메일의 버튼에서는 받은 메일에 답해요.
  const agree = $("#agree");
  if (agree) agree.addEventListener("click", () => send(agree, { action: "agree" }, finish("done")));
  const refuse = $("#refuse-ok");
  if (refuse) refuse.addEventListener("click", () => send(refuse, agree ? { action: "refuse" } : { agree: false }, finish("refused")));
  const tell = $("#tell");
  if (tell) tell.addEventListener("click", async (e) => {
    const text = "${t("멈칫 가입에 동의했어. 앱을 열면 바로 가입할 수 있어.")}";
    if (navigator.share) return navigator.share({ text }).catch(() => {});
    try { await navigator.clipboard.writeText(text); e.target.textContent = "${t("보낼 말을 복사했어요")}"; } catch {}
  });
  const cancel = $("#cancel-ok");
  if (cancel) cancel.addEventListener("click", () => send(cancel, { action: "cancel" }, finish("canceled")));
})();`;

function page(t, title, body, status, res) {
  const nonce = crypto.randomBytes(16).toString("base64");
  const ogTitle = t("자녀가 보호자 동의를 부탁했어요");
  const ogDesc = t("멈칫은 휴대폰을 덜 쓰는 습관을 돕는 앱이에요. 만 14세 미만은 가입할 때 보호자 동의가 필요해요.");
  const image = `https://${HOST}/og-guardian${t.lang === "ja" ? "-ja" : ""}.png`;
  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Content-Security-Policy",
    `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'self' https://cdn.jsdelivr.net/gh/orioncactus/; font-src https://cdn.jsdelivr.net/gh/orioncactus/; img-src 'self' data:; connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'`);
  res.status(status).send(`<!DOCTYPE html>
<html lang="${t.lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${title}</title>
<meta name="robots" content="noindex">
<meta name="theme-color" content="#ffffff">
<meta name="format-detection" content="telephone=no">
<meta property="og:type" content="website">
<meta property="og:site_name" content="${t("멈칫")}">
<meta property="og:title" content="${ogTitle}">
<meta property="og:description" content="${ogDesc}">
<meta property="og:image" content="${image}">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="/favicon.png">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
<link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v1.3.9/dist/web/variable/pretendardvariable-dynamic-subset.min.css">
<link rel="stylesheet" href="/guardian.css">
</head>
<body>
${body}
<script nonce="${nonce}">${script(t)}</script>
</body>
</html>`);
}

module.exports = async (req, res) => {
  const q = req.query || {};
  const manage = q.token !== undefined;
  const key = String((manage ? q.token : q.code) || "");
  const valid = KEY.test(key);

  if (req.method === "POST") {
    res.setHeader("Cache-Control", "no-store");
    const b = req.body && typeof req.body === "object" ? req.body : {};
    if (!valid) return res.status(410).json({ ok: false, code: "GUARDIAN_CLOSED" });
    let r;
    if (manage) r = ["agree", "refuse", "cancel"].includes(b.action) ? await call("guardian-manage", { token: key, action: b.action }) : { ok: false, code: "BAD_REQUEST" };
    else if (b.action === "status") r = await call("guardian-answer", { code: key });
    else if (typeof b.agree !== "boolean") r = { ok: false, code: "BAD_REQUEST" };
    else r = await call("guardian-answer", { code: key, agree: b.agree, resend: b.resend === true, email: String(b.email || "") });
    return res.status(200).json(r.ok ? { ok: true, status: r.data.status } : { ok: false, code: r.code });
  }

  const help = (k) => page(t, t(HELP[k][0]), message(t, t(HELP[k][0]), t(HELP[k][1]), HELP[k][2]), k === "busy" ? 503 : 200, res);
  // 자녀가 부탁한 언어로 보여줘요. 부탁을 찾을 수 없으면 브라우저 언어를 따라요.
  let t = texts(/^ja/i.test(req.headers["accept-language"] || "") ? "ja" : "ko");
  if (!valid) return help("closed");
  const r = await call(manage ? "guardian-manage" : "guardian-answer", manage ? { token: key } : { code: key });
  if (!r.ok) return help(r.code !== "GUARDIAN_CLOSED" ? "busy" : manage ? "managed" : "closed");
  t = texts(r.data.lang);
  if (manage && r.data.status === "pending") return page(t, t("보호자 동의 | 멈칫"), decidePage(t), 200, res);
  if (manage) return r.data.status === "agreed" ? page(t, t("보호자 동의 내용 | 멈칫"), managePage(t, r.data), 200, res) : help("managed");
  if (r.data.status !== "pending") return help(HELP[r.data.status] ? r.data.status : "closed");
  return page(t, t("보호자 동의 | 멈칫"), askPage(t, r.data.mail_hint), 200, res);
};
