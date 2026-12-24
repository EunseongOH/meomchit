// 초대 링크 페이지(/i/{code}). 서버에서 바로 그려서 보내요.
// 1) 카카오톡, 인스타그램 DM, X, 텔레그램 같은 메신저가 링크 미리보기를 만들 때 읽는 태그(og:*)에
//    보낸 사람, 앱 이름, 기간, 카드 이미지가 들어가요.
// 2) 앱이 없는 사람도 도전장만 읽고 멈칫이 어떤 앱인지 알 수 있게 소개를 같이 보여 줘요.
// 3) "참여하기"는 안드로이드에서 앱이 있으면 앱을, 없으면 Play 스토어(초대 코드 포함)를 열어요.

const SUPABASE_URL = "https://ezfqlvighxeqpioqgyar.supabase.co";
const ANON_KEY = "sb_publishable_reZv0MxcXjwHC2oOeC4gzg_o2D0sSxk"; // 공개 값(앱에도 들어 있어요)
const HOST = "meomchit.sortify.kr";
const PKG = "app.mumchit";
const CRIT = { fewer_opens: "덜 연 사람", goal_days: "목표 지킨 날이 많은 사람", most_reduced: "더 줄인 사람" };

const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

async function preview(code) {
  try {
    const r = await fetch(`${SUPABASE_URL}/functions/v1/invite-preview`, {
      method: "POST",
      headers: { "content-type": "application/json", apikey: ANON_KEY, authorization: `Bearer ${ANON_KEY}` },
      body: JSON.stringify({ code }),
      signal: AbortSignal.timeout(4000),
    });
    return r.ok ? await r.json() : null;
  } catch {
    return null;
  }
}

function platform(ua) {
  if (/android/i.test(ua)) return "android";
  if (/iphone|ipad|ipod/i.test(ua)) return "ios";
  return "desktop";
}

module.exports = async (req, res) => {
  const raw = String((req.query && req.query.code) || "");
  const code = /^[A-Za-z0-9]{8}$/.test(raw) ? raw.toUpperCase() : null;
  const p = code ? await preview(code) : null;
  // 이미 시작했거나 자리가 찬 도전도 앱에서 열어서 만든 사람과 연결할 수 있어요.
  const late = p && p.kind === "challenge" && (p.state === "started" || p.state === "full") ? p.state : null;
  const valid = !!(p && p.valid) || !!late;
  const challenge = valid && p.kind === "challenge";
  const name = p && p.inviter_nickname ? p.inviter_nickname : "멈칫 사용자";

  const store = `https://play.google.com/store/apps/details?id=${PKG}` + (code ? `&referrer=${encodeURIComponent("invite=" + code)}` : "");
  const pageUrl = `https://${HOST}/i/${code || ""}`;
  const intentUrl = code
    ? `intent://${HOST}/i/${code}#Intent;scheme=https;package=${PKG};S.browser_fallback_url=${encodeURIComponent(store)};end`
    : store;
  const os = platform(req.headers["user-agent"] || "");

  // 미리보기 문구와 이미지
  let ogTitle = "멈칫에서 초대가 왔어요";
  let ogDesc = "링크를 열면 받은 도전을 볼 수 있어요";
  if (challenge) {
    ogTitle = `${name}님이 ${p.app_label} ${p.days}일 도전을 보냈어요`;
    ogDesc = `${CRIT[p.criterion] || "덜 연 사람"}이 이겨요` + (p.bet ? `. 진 사람은 ${p.bet}` : "");
  } else if (valid) {
    ogTitle = `${name}님이 같이 줄이자고 해요`;
    ogDesc = "같은 앱을 정해서 함께 덜 열어요. 링크를 누르면 바로 연결돼요.";
  }
  const ogImage = valid && p.card ? `${SUPABASE_URL}/storage/v1/object/public/${p.card}` : `https://${HOST}/og.png`;

  // 카드 안 문구
  let label, line1, line2, facts = "", cta, note;
  if (late) {
    label = `${esc(name)}님의 도전장`;
    line1 = late === "full" ? "자리가" : "이미 시작한";
    line2 = late === "full" ? "다 찼어요" : "도전이에요";
    facts = `<p class="lead">${esc(name)}님과 연결해 두면 다음 도전을 같이 할 수 있어요.</p>`;
    cta = "앱에서 연결하기";
  } else if (challenge) {
    label = `${esc(name)}님의 도전장`;
    line1 = esc(p.app_label);
    line2 = "덜 여는 사람이 이겨요";
    facts = `<dl class="facts">
      ${p.gathered > 1 ? `<div><dt>모인 사람</dt><dd>${esc(p.gathered)}명</dd></div>` : ""}
      <div><dt>기간</dt><dd>${esc(p.days)}일, 시작한 다음 날부터</dd></div>
      <div><dt>이기는 기준</dt><dd>${esc(CRIT[p.criterion] || "덜 연 사람")}</dd></div>
      ${p.bet ? `<div><dt>내기</dt><dd>진 사람이 ${esc(p.bet)}</dd></div>` : ""}
    </dl>`;
    cta = "참여하기";
  } else if (valid) {
    label = "멈칫 초대장";
    line1 = `${esc(name)}님이`;
    line2 = "같이 줄이자고 해요";
    cta = "같이 하기";
  } else {
    label = "멈칫";
    line1 = "이 초대는";
    line2 = "더 열 수 없어요";
    facts = `<p class="lead">기간이 지났거나 취소된 초대예요. 보낸 사람에게 새 링크를 받아 보세요.</p>`;
    cta = "멈칫 알아보기";
  }

  let button, foot;
  if (os === "ios") {
    button = `<span class="btn off" aria-disabled="true">iPhone 앱은 준비 중이에요</span>`;
    foot = "지금은 안드로이드에서 쓸 수 있어요. iPhone 앱이 나오면 이 링크로 받을 수 있어요.";
  } else if (os === "android") {
    button = `<a class="btn" href="${valid ? esc(intentUrl) : esc(store)}">${cta}</a>`;
    foot = valid ? "멈칫이 없으면 Play 스토어로 가요. 설치하고 열면 이 초대가 바로 이어져요." : "";
  } else {
    button = `<a class="btn" href="${esc(store)}">Play 스토어에서 보기</a>`;
    foot = "휴대폰에서 이 링크를 열면 바로 받을 수 있어요.";
  }

  const html = `<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${esc(ogTitle)}</title>
<meta name="robots" content="noindex">
<meta name="theme-color" content="#ffffff">
<meta property="og:type" content="website">
<meta property="og:site_name" content="멈칫">
<meta property="og:url" content="${esc(pageUrl)}">
<meta property="og:title" content="${esc(ogTitle)}">
<meta property="og:description" content="${esc(ogDesc)}">
<meta property="og:image" content="${esc(ogImage)}">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${esc(ogTitle)}">
<meta name="twitter:description" content="${esc(ogDesc)}">
<meta name="twitter:image" content="${esc(ogImage)}">
<link rel="icon" href="/favicon.png">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
<link rel="preconnect" href="https://cdn.jsdelivr.net">
<link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v1.3.9/dist/web/variable/pretendardvariable-dynamic-subset.min.css">
<link rel="stylesheet" href="/invite.css">
</head>
<body>
<main>
  <div class="brand">멈칫</div>
  <section class="card">
    <p class="label">${label}</p>
    <h1>${line1}<br>${line2}</h1>
    <img class="shimi" src="/img/shimi-cheer.webp" alt="" width="480" height="480">
  </section>
  ${facts}
  <section class="about">
    <h2>멈칫은 이런 앱이에요</h2>
    <ol>
      <li><b>정한 앱을 열면 잠시 멈춰요</b><span>열기 전에 짧은 화면이 먼저 떠서 정말 열지 한 번 더 생각하게 해요.</span></li>
      <li><b>같은 앱을 정해서 함께 줄여요</b><span>정해진 기간 동안 그 앱을 누가 덜 여는지 매일 점수가 쌓여요.</span></li>
      <li><b>보이는 건 연 횟수뿐이에요</b><span>도전 중인 앱의 연 횟수만 서로에게 보여요. 다른 앱 기록과 사용 시간은 보이지 않아요.</span></li>
    </ol>
  </section>
</main>
<footer class="bar">
  ${button}
  ${foot ? `<p class="note">${foot}</p>` : ""}
</footer>
</body>
</html>`;

  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.setHeader("Cache-Control", "public, max-age=0, s-maxage=30, stale-while-revalidate=300");
  res.setHeader("Vary", "User-Agent");
  res.status(valid || !code ? 200 : 410).send(html);
};
