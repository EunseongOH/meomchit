// 보호자 동의 페이지.
// /g/{code}: 자녀가 보낸 링크. 멈칫이 어떤 앱인지 먼저 알려 주고, 동의 내용, 이름과 이메일, 메일 확인 기다리기, 완료 순서로 이어져요.
// 동의는 메일의 버튼으로 끝나서, 기다리는 동안 동의했는지 확인해요.
// /g/m/{token}: 동의 메일의 버튼. 여기서 동의하고, 나중에 동의한 내용을 다시 보거나 취소해요.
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

// 여러 화면에서 같이 쓰는 조각

const infoBox = `<dl class="info">
  <h2>멈칫이 받는 자녀 정보</h2>
  <div><dt>받는 정보</dt><dd>로그인 회원 번호, 닉네임, 기기 정보, 줄이기로 한 앱을 연 횟수</dd></div>
  <div><dt>쓰는 곳</dt><dd>로그인, 알림, 가족이나 친구와 함께하기</dd></div>
  <div><dt>보관</dt><dd>탈퇴하면 30일 뒤에 지워요</dd></div>
</dl>`;

const links = `<button class="link" data-open="see">친구가 자녀의 기록을 볼 수 있나요?</button>
<a class="link" href="/privacy/" target="_blank" rel="noopener">개인정보처리방침 전체 보기</a>`;

const seeSheet = `<dialog id="see" aria-labelledby="see-t">
  <h2 id="see-t">친구는 자녀가 함께 줄이기로 한 앱의 기록만 볼 수 있어요</h2>
  <p>초대를 받아 자녀와 함께 참여한 사람에게만 보여요.</p>
  <dl class="see">
    <div><dt>볼 수 있어요</dt><dd>닉네임, 함께 줄이는 앱을 연 횟수</dd></div>
    <div><dt>볼 수 없어요</dt><dd>다른 앱 기록, 사용 시간, 화면 내용, 대화</dd></div>
    <div><dt>할 수 없어요</dt><dd>자녀 휴대폰을 잠그거나 조작하기</dd></div>
  </dl>
  <button class="btn" data-close>확인했어요</button>
</dialog>`;

// 동의한 뒤와 동의하지 않은 뒤. 부탁 링크와 메일의 버튼이 같이 써요.
const ends = `<section class="step center" id="done" hidden>
  <main><img class="face" src="/img/shimi-cheer.webp" alt="" width="160" height="160"><h1>동의가 끝났어요</h1>
    <p class="sub">이제 자녀가 멈칫에 가입할 수 있어요. 동의한 내용은 받은 메일의 버튼에서 다시 보거나 취소할 수 있어요.</p></main>
  <footer><button class="btn" id="tell">자녀에게 알려주기</button><a class="ghost" href="/">멈칫 더 알아보기</a></footer>
</section>
<section class="step center" id="refused" hidden>
  <main><img class="face" src="/img/shimi-calm.webp" alt="" width="160" height="160"><h1>동의하지 않는다고 전했어요</h1>
    <p class="sub">자녀는 지금처럼 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀에게 다시 부탁해 달라고 해 주세요.</p></main>
  <footer><a class="ghost" href="/">멈칫 더 알아보기</a></footer>
</section>`;

const refuseSheet = `<dialog id="refuse" aria-labelledby="refuse-t">
  <h2 id="refuse-t">동의하지 않을까요?</h2>
  <p>자녀는 가입 없이 혼자 쓸 수 있어요. 마음이 바뀌면 자녀가 다시 부탁할 수 있어요.</p>
  <p class="error" role="alert"></p>
  <button class="btn" id="refuse-ok">동의하지 않을게요</button><button class="ghost" data-close>다시 볼게요</button>
</dialog>`;

const message = (title, body, mood = "calm", button = `<a class="btn" href="/">멈칫 알아보기</a>`) => `<section class="step center">
  <main><img class="face" src="/img/shimi-${mood}.webp" alt="" width="160" height="160"><h1>${title}</h1><p class="sub">${body}</p></main>
  <footer>${button}</footer>
</section>`;

/** hint가 있으면 이미 동의 메일을 보냈어요. 메일 확인을 기다리는 화면부터 보여줘요. */
function askPage(hint) {
  return `<section class="step" id="intro"${hint ? " hidden" : ""}>
  <main>
    <div class="brand">멈칫</div>
    <img class="face small" src="/img/shimi-cheer.webp" alt="" width="96" height="96">
    <h1>자녀가 멈칫을 쓰고 싶어 해요</h1>
    <p class="sub">휴대폰을 덜 쓰는 습관을 스스로 만드는 앱이에요</p>
    <h2>이렇게 도와줘요</h2>
    <ol class="how">
      <li><b>앱을 열기 전에 잠시 멈춰요</b><span>사용 시간을 줄이고 싶은 앱을 열면 제한 화면이 먼저 떠서 한 번 더 생각하게 해요.</span></li>
      <li><b>사용을 줄일 앱과 목표를 스스로 정해요</b><span>억지로 막는 대신, 직접 정한 약속을 지키게 도와요.</span></li>
      <li><b>가족, 친구와 같이 줄여요</b><span>같은 앱을 얼마나 덜 열었는지 서로 보면서 응원해요.</span></li>
    </ol>
    <h2>안심하고 쓸 수 있어요</h2>
    <ul class="safe">
      <li>초대받은 사람끼리만 함께할 수 있어요</li>
      <li>함께하는 사람은 줄이기로 한 앱을 몇 번 열었는지만 볼 수 있어요</li>
      <li>화면 내용이나 대화는 읽지 않아요</li>
    </ul>
  </main>
  <footer><button class="btn" data-go="consent">가입 동의 내용 보기</button><button class="ghost" data-open="refuse">동의하지 않을게요</button></footer>
</section>
<section class="step" id="consent" hidden>
  <main>
    <button class="back" data-go="intro" aria-label="뒤로"></button>
    <h1>자녀가 멈칫에 가입하려면 보호자 동의가 필요해요</h1>
    <p class="sub">만 14세 미만이라 법에 따라 확인하고 있어요</p>
    ${infoBox}
    <p class="hint">동의하지 않아도 자녀는 가입 없이 혼자 쓸 수 있어요.</p>
    ${links}
  </main>
  <footer>
    <button class="btn" data-go="email">동의하러 가기</button><button class="ghost" data-open="refuse">동의하지 않을게요</button>
  </footer>
</section>
<section class="step" id="email" hidden>
  <main>
    <button class="back" data-go="consent" aria-label="뒤로"></button>
    <h1>동의 내용을 이메일로 보내드릴게요</h1>
    <p class="sub">받은 메일에서 버튼을 누르면 동의가 끝나요</p>
    <form id="form" novalidate>
      <label class="field"><span>보호자 이름</span><input id="name" autocomplete="name" maxlength="20" required></label>
      <label class="field"><span>보호자 이메일</span><input id="mail" type="email" inputmode="email" autocomplete="email" autocapitalize="none" maxlength="254" placeholder="name@example.com" required></label>
    </form>
    <p class="hint">이름과 이메일은 동의를 확인하고 기록하는 데만 사용해요. 광고 메일은 보내지 않아요.</p>
    <p class="error" role="alert"></p>
  </main>
  <footer><button class="btn" form="form" id="send" disabled>동의 메일 받기</button></footer>
</section>
<section class="step" id="wait"${hint ? "" : " hidden"}>
  <main>
    <div class="brand">멈칫</div>
    <h1>메일에서 동의해 주세요</h1>
    <p class="sub"><b id="to">${esc(hint)}</b>에 동의 내용을 보냈어요</p>
    <ol class="how">
      <li><b>메일함에서 멈칫이 보낸 메일을 열어요</b><span>제목은 “[멈칫] 자녀 가입에 동의해 주세요”예요. 안 보이면 스팸함도 확인해 주세요.</span></li>
      <li><b>“확인하고 동의하기”를 눌러요</b><span>내용을 확인하고 동의하면 자녀가 바로 가입할 수 있어요.</span></li>
    </ol>
    <p class="hint">이 화면은 닫아도 괜찮아요.</p>
    <p class="note" role="status"></p>
    <p class="error" role="alert"></p>
  </main>
  <footer><a class="btn" id="inbox" target="_blank" rel="noopener" hidden></a><button class="ghost" id="again">메일 다시 받기</button><button class="ghost" data-go="email">다른 이메일로 받기</button></footer>
</section>
${ends}
${seeSheet}
${refuseSheet}`;
}

/** 메일의 버튼을 누르면 나오는 화면. 메일 앱이 링크를 미리 열어 볼 수 있어서, 동의는 이 화면에서 눌러야 끝나요. */
const decidePage = () => `<section class="step" id="decide">
  <main>
    <div class="brand">멈칫</div>
    <h1>자녀의 멈칫 가입에 동의할까요?</h1>
    <p class="sub">보호자(법정대리인)로서 자녀의 가입과 아래 정보 이용에 동의하는 거예요</p>
    ${infoBox}
    <p class="hint">동의하지 않아도 자녀는 가입 없이 혼자 쓸 수 있어요.</p>
    ${links}
    <p class="error" role="alert"></p>
  </main>
  <footer><button class="btn" id="agree">동의할게요</button><button class="ghost" data-open="refuse">동의하지 않을게요</button></footer>
</section>
${ends}
${seeSheet}
${refuseSheet}`;

function managePage(d) {
  const day = new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", year: "numeric", month: "long", day: "numeric" }).format(new Date(d.agreed_at));
  return `<section class="step" id="manage">
  <main>
    <div class="brand">멈칫</div>
    <h1>자녀의 멈칫 가입에 동의했어요</h1>
    <p class="sub">${d.joined ? "자녀가 가입해서 쓰고 있어요" : "자녀가 아직 가입하지 않았어요"}</p>
    <dl class="facts">
      <div><dt>동의한 날</dt><dd>${esc(day)}</dd></div>
      <div><dt>보호자</dt><dd>${esc(d.name)}</dd></div>
      <div><dt>이메일</dt><dd>${esc(d.email)}</dd></div>
    </dl>
    ${infoBox}
    ${links}
  </main>
  <footer><button class="ghost critical" data-open="cancel">동의 취소하기</button></footer>
</section>
<section class="step center" id="canceled" hidden>
  <main><img class="face" src="/img/shimi-calm.webp" alt="" width="160" height="160"><h1>동의를 취소했어요</h1>
    <p class="sub">멈칫에 저장된 자녀의 계정과 기록, 보호자 정보를 지웠어요.</p></main>
  <footer><a class="btn" href="/">확인</a></footer>
</section>
${seeSheet}
<dialog id="cancel" aria-labelledby="cancel-t">
  <h2 id="cancel-t">동의를 취소할까요?</h2>
  <p>자녀의 계정과 함께한 기록을 바로 지우고, 되돌릴 수 없어요. 자녀 휴대폰에서 혼자 쓰는 기능은 그대로 쓸 수 있어요.</p>
  <p class="error" role="alert"></p>
  <button class="btn critical" id="cancel-ok">동의 취소하기</button><button class="ghost" data-close>그대로 둘게요</button>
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

const SCRIPT = `(() => {
  const $ = (s, el = document) => el.querySelector(s);
  const errors = {
    GUARDIAN_CLOSED: "이미 답했거나 기간이 지난 링크예요",
    GUARDIAN_NOT_READY: "보호자 동의는 아직 준비 중이에요. 자녀는 가입 없이 혼자 쓸 수 있어요.",
    MAIL_LIMIT: "이 이메일로는 오늘 메일을 더 보낼 수 없어요. 내일 다시 해 주세요.",
    MAIL_BUSY: "오늘은 동의 메일을 더 보낼 수 없어요. 내일 이 링크를 다시 열어 주세요.",
    MAIL_FAILED: "메일을 보내지 못했어요. 주소를 확인하고 다시 해 주세요.",
    BAD_REQUEST: "이름과 이메일을 다시 확인해 주세요",
  };
  const show = (id) => {
    document.querySelectorAll(".step").forEach((s) => { s.hidden = s.id !== id; });
    document.querySelectorAll("dialog[open]").forEach((d) => d.close());
    scrollTo(0, 0);
  };
  const steps = ["intro", "consent", "email", "wait"];
  const first = $("#wait") && !$("#wait").hidden ? "wait" : "intro";
  // 휴대폰의 뒤로 가기도 앞 단계로 가요.
  const go = (id) => { if (steps.indexOf(id) > steps.indexOf(history.state || first)) history.pushState(id, ""); else history.replaceState(id, ""); show(id); };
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
      else error.textContent = errors[d.code] || "잠시 뒤 다시 해 주세요";
    } catch { error.textContent = "인터넷에 연결되면 다시 해 주세요"; }
    button.disabled = false;
    button.classList.remove("busy");
  }
  if ($("#intro")) {
    const name = $("#name"), mail = $("#mail"), button = $("#send");
    const ok = () => /^[가-힣a-zA-Z ]{2,20}$/.test(name.value.trim()) && /^[^\\s@]+@[^\\s@]+\\.[a-zA-Z]{2,}$/.test(mail.value.trim());
    const check = () => { button.disabled = !ok(); };
    name.addEventListener("input", check);
    mail.addEventListener("input", check);
    // 많이 쓰는 메일은 메일함을 바로 열 수 있게 해요.
    const boxes = { "naver.com": ["네이버 메일", "https://mail.naver.com"], "gmail.com": ["Gmail", "https://mail.google.com"], "daum.net": ["다음 메일", "https://mail.daum.net"], "hanmail.net": ["다음 메일", "https://mail.daum.net"], "kakao.com": ["카카오메일", "https://mail.kakao.com"], "nate.com": ["네이트 메일", "https://mail.nate.com"] };
    const box = () => {
      const b = boxes[$("#to").textContent.split("@")[1]], a = $("#inbox");
      a.hidden = !b;
      if (b) { a.textContent = b[0] + " 열기"; a.href = b[1]; }
    };
    box();
    $("#form").addEventListener("submit", (e) => {
      e.preventDefault();
      if (ok() && !button.classList.contains("busy")) send(button, { agree: true, name: name.value.trim(), email: mail.value.trim() }, () => { $("#to").textContent = mail.value.trim(); $("#wait .note").textContent = ""; box(); go("wait"); watch(); });
    });
    $("#again").addEventListener("click", (e) => { $("#wait .note").textContent = ""; send(e.target, { agree: true, resend: true }, () => { $("#wait .note").textContent = "메일을 다시 보냈어요"; }); });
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
    const text = "멈칫 가입에 동의했어. 앱을 열면 바로 가입할 수 있어.";
    if (navigator.share) return navigator.share({ text }).catch(() => {});
    try { await navigator.clipboard.writeText(text); e.target.textContent = "보낼 말을 복사했어요"; } catch {}
  });
  const cancel = $("#cancel-ok");
  if (cancel) cancel.addEventListener("click", () => send(cancel, { action: "cancel" }, finish("canceled")));
})();`;

function page(title, body, status, res) {
  const nonce = crypto.randomBytes(16).toString("base64");
  const ogTitle = "자녀가 보호자 동의를 부탁했어요";
  const ogDesc = "멈칫은 휴대폰을 덜 쓰는 습관을 돕는 앱이에요. 만 14세 미만은 가입할 때 보호자 동의가 필요해요.";
  const image = `https://${HOST}/og-guardian.png`;
  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Content-Security-Policy",
    `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'self' https://cdn.jsdelivr.net; font-src https://cdn.jsdelivr.net; img-src 'self' data:; connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'`);
  res.status(status).send(`<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${title}</title>
<meta name="robots" content="noindex">
<meta name="theme-color" content="#ffffff">
<meta name="format-detection" content="telephone=no">
<meta property="og:type" content="website">
<meta property="og:site_name" content="멈칫">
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
<script nonce="${nonce}">${SCRIPT}</script>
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
    else r = await call("guardian-answer", { code: key, agree: b.agree, resend: b.resend === true, name: String(b.name || ""), email: String(b.email || "") });
    return res.status(200).json(r.ok ? { ok: true, status: r.data.status } : { ok: false, code: r.code });
  }

  const help = (k) => page(HELP[k][0], message(...HELP[k]), k === "busy" ? 503 : 200, res);
  if (!valid) return help("closed");
  const r = await call(manage ? "guardian-manage" : "guardian-answer", manage ? { token: key } : { code: key });
  if (!r.ok) return help(r.code !== "GUARDIAN_CLOSED" ? "busy" : manage ? "managed" : "closed");
  if (manage && r.data.status === "pending") return page("보호자 동의 | 멈칫", decidePage(), 200, res);
  if (manage) return r.data.status === "agreed" ? page("보호자 동의 내용 | 멈칫", managePage(r.data), 200, res) : help("managed");
  if (r.data.status !== "pending") return help(HELP[r.data.status] ? r.data.status : "closed");
  return page("보호자 동의 | 멈칫", askPage(r.data.mail_hint), 200, res);
};
