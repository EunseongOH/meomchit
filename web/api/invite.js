// 초대 링크 페이지(/i/{code}). 서버에서 바로 그려서 보내요.
// 1) 카카오톡, 인스타그램 DM, X, 텔레그램 같은 메신저가 링크 미리보기를 만들 때 읽는 태그(og:*)에
//    보낸 사람, 앱 이름, 기간, 카드 이미지가 들어가요.
//    미리보기는 보낸 사람의 언어(?l=en, ?l=ja)로, 페이지는 받은 사람의 브라우저 언어로 보여 줘요.
// 2) 앱이 없는 사람도 도전장만 읽고 멈칫이 어떤 앱인지 알 수 있게 소개를 같이 보여 줘요.
// 3) "참여하기"는 안드로이드에서 앱이 있으면 앱을, 없으면 Play 스토어(초대 코드 포함)를 열어요.

const SUPABASE_URL = "https://ezfqlvighxeqpioqgyar.supabase.co";
const ANON_KEY = "sb_publishable_reZv0MxcXjwHC2oOeC4gzg_o2D0sSxk"; // 공개 값(앱에도 들어 있어요)
const HOST = "meomchit.sortify.kr";
const PKG = "app.mumchit";

/** 언어별 문구. 값을 넣는 함수는 이미 esc()를 거친 값을 받아요(미리보기 태그는 만들 때 한 번에 esc해요). */
const TEXT = {
  ko: {
    bets: ["설거지하기", "소원 들어주기", "간식 사기", "커피 사기", "저녁 차리기", "노래 한 곡 부르기"],
    brand: "멈칫", someone: "멈칫 사용자",
    crit: { fewer_opens: "덜 연 사람", goal_days: "목표 지킨 날이 많은 사람", most_reduced: "더 줄인 사람" },
    ogTitle: "멈칫에서 초대가 왔어요", ogDesc: "링크를 열면 받은 도전을 볼 수 있어요",
    ogChallenge: (n, app, d) => `${n}님이 ${app} 줄이기 ${d}일 도전을 보냈어요`,
    ogRule: (c, bet) => `${c}이 이겨요` + (bet ? `. 진 사람은 ${bet}` : ""),
    ogFriend: (n) => `${n}님이 같이 줄이자고 해요`, ogFriendDesc: "같은 앱을 정해서 함께 덜 열어요. 링크를 누르면 바로 연결돼요.",
    from: (n) => `${n}님의 도전장`,
    full: ["자리가", "다 찼어요"], started: ["이미 시작한", "도전이에요"],
    lateLead: (n) => `${n}님과 연결해 두면 다음 도전을 같이 할 수 있어요.`, lateCta: "앱에서 연결하기",
    line2: "덜 여는 사람이 이겨요",
    gathered: "모인 사람", people: (n) => `${n}명`, period: "기간", days: (d) => `${d}일, 시작한 다음 날부터`,
    criterion: "이기는 기준", bet: "내기", loser: (b) => `진 사람이 ${b}`, join: "참여하기",
    friendLabel: "멈칫 초대장", friend: (n) => [`${n}님이`, "같이 줄이자고 해요"], friendCta: "같이 하기",
    closed: ["이 초대는", "더 열 수 없어요"], closedLead: "기간이 지났거나 취소된 초대예요. 보낸 사람에게 새 링크를 받아 보세요.", about: "멈칫 알아보기",
    ios: "iPhone 앱은 준비 중이에요", iosNote: "지금은 안드로이드에서 쓸 수 있어요. iPhone 앱이 나오면 이 링크로 받을 수 있어요.",
    androidNote: "멈칫이 없으면 Play 스토어로 가요. 설치하고 열면 이 초대가 바로 이어져요.",
    store: "Play 스토어에서 보기", storeNote: "휴대폰에서 이 링크를 열면 바로 받을 수 있어요.",
    head: "멈칫은 이런 앱이에요",
    points: [
      ["정한 앱을 열면 잠시 멈춰요", "열기 전에 짧은 화면이 먼저 떠서 정말 열지 한 번 더 생각하게 해요."],
      ["같은 앱을 정해서 함께 줄여요", "정해진 기간 동안 그 앱을 누가 덜 여는지 매일 점수가 쌓여요."],
      ["보이는 건 연 횟수뿐이에요", "도전 중인 앱의 연 횟수만 서로에게 보여요. 다른 앱 기록과 사용 시간은 보이지 않아요."],
    ],
  },
  en: {
    bets: ["Do the dishes", "Grant one wish", "Buy snacks", "Buy coffee", "Make dinner", "Sing a song"],
    brand: "Restnote", someone: "Someone on Restnote",
    crit: { fewer_opens: "Fewest opens", goal_days: "Most days on goal", most_reduced: "Biggest drop" },
    ogTitle: "You’re invited to Restnote", ogDesc: "Open the link to see your invite",
    ogChallenge: (n, app, d) => `${n} invited you to cut back on ${app} for ${d} days`,
    ogRule: (c, bet) => `${c} wins` + (bet ? `. Loser has to: ${bet}` : ""),
    ogFriend: (n) => `${n} wants to cut back with you`, ogFriendDesc: "Pick the same app and open it less, together. Tap the link to connect.",
    from: (n) => `A challenge from ${n}`,
    full: ["This challenge", "is full"], started: ["This challenge", "has already started"],
    lateLead: (n) => `Connect with ${n} now to join the next one together.`, lateCta: "Connect in the app",
    line2: "Open it less to win",
    gathered: "Joined so far", people: (n) => n, period: "Length", days: (d) => `${d} days, from the next day`,
    criterion: "How to win", bet: "Friendly bet", loser: (b) => `Loser has to: ${b}`, join: "Join the challenge",
    friendLabel: "Your Restnote invite", friend: (n) => [n, "wants to cut back with you"], friendCta: "Do it together",
    closed: ["This invite", "is no longer open"], closedLead: "It has expired or was canceled. Ask the person who sent it for a new link.", about: "See what Restnote does",
    ios: "Coming to iPhone", iosNote: "Restnote is on Android for now. Once it’s on iPhone, you can get it from this same link.",
    androidNote: "Don’t have Restnote yet? You’ll go to Google Play. Open the app once it’s installed and this invite will be waiting.",
    store: "See it on Google Play", storeNote: "Open this link on your phone to accept.",
    head: "What is Restnote?",
    points: [
      ["A short pause before you open an app", "When you open an app you’ve chosen to limit, a brief screen comes first so you can decide if you really want to."],
      ["Cut back on the same app, together", "Pick an app and a number of days, then see each day who opens it less."],
      ["Only your open count is shared", "You see each other’s open count for the app in the challenge. Other apps and screen time stay private."],
    ],
  },
  ja: {
    bets: ["皿洗いをする", "お願いをひとつ聞く", "おやつをおごる", "コーヒーをおごる", "夕食を作る", "1曲歌う"],
    brand: "Restnote", someone: "Restnoteのお友だち",
    crit: { fewer_opens: "開いた回数が少ない人", goal_days: "目標を守った日が多い人", most_reduced: "いちばん減らせた人" },
    ogTitle: "Restnoteの招待が届きました", ogDesc: "リンクを開くと、届いた招待を確認できます",
    ogChallenge: (n, app, d) => `${n}さんから「${app}を減らす${d}日間チャレンジ」が届きました`,
    ogRule: (c, bet) => `${c}が勝ち` + (bet ? `。負けた人は「${bet}」` : ""),
    ogFriend: (n) => `${n}さんから「いっしょに減らそう」`, ogFriendDesc: "同じアプリを決めて、いっしょに開く回数を減らします。リンクを開くとつながれます。",
    from: (n) => `${n}さんからのチャレンジ`,
    full: ["このチャレンジは", "定員に達しました"], started: ["すでに始まった", "チャレンジです"],
    lateLead: (n) => `${n}さんとつながっておくと、次のチャレンジをいっしょにできます。`, lateCta: "アプリでつながる",
    line2: "開かない人が勝ち",
    gathered: "参加者", people: (n) => `${n}人`, period: "期間", days: (d) => `${d}日間（開始の翌日から）`,
    criterion: "勝ちの決め方", bet: "罰ゲーム", loser: (b) => `負けた人は「${b}」`, join: "参加する",
    friendLabel: "Restnoteの招待状", friend: (n) => [`${n}さんから`, "招待が届きました"], friendCta: "いっしょに始める",
    closed: ["この招待は", "もう開けません"], closedLead: "期限が切れたか、取り消された招待です。送ってくれた人に、新しいリンクをもらってください。", about: "Restnoteについて見る",
    ios: "iPhone版は準備中です", iosNote: "いまはAndroidで使えます。iPhone版ができたら、このリンクからダウンロードできます。",
    androidNote: "Restnoteが入っていない場合は、Google Playが開きます。インストールして開くと、この招待の続きから始められます。",
    store: "Google Playで見る", storeNote: "スマホでこのリンクを開くと、招待を受けられます。",
    head: "Restnoteはこんなアプリです",
    points: [
      ["アプリを開く前に、ひと呼吸", "決めておいたアプリを開くと、先に短い画面が出ます。本当に開くか、もう一度考えられます。"],
      ["同じアプリを、いっしょに減らす", "決めた期間、だれがいちばん開かなかったかを毎日比べられます。"],
      ["見えるのは開いた回数だけ", "お互いに見えるのは、チャレンジ中のアプリを開いた回数だけです。ほかのアプリの記録や使用時間は見えません。"],
    ],
  },
};

/** 준비된 내기는 번호(preset:bet.1)로 와요. 앱의 bet_presets와 순서가 같아야 해요(scripts/check_strings.py가 확인해요). */
function betText(t, bet) {
  const m = /^preset:bet\.(\d+)$/.exec(bet || "");
  return m ? t.bets[m[1] - 1] || null : bet;
}

/** Accept-Language에서 가장 앞에 있는 언어. 한국어와 일본어가 아니면 영어예요. 값이 없으면 null이에요. */
function browserLanguage(header) {
  const first = String(header || "").split(",")[0].trim().slice(0, 2).toLowerCase();
  if (!/^[a-z]{2}$/.test(first)) return null;
  return TEXT[first] ? first : "en";
}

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
  const sent = String((req.query && req.query.l) || "");
  const ogLang = Object.hasOwn(TEXT, sent) ? sent : "ko";
  const lang = browserLanguage(req.headers["accept-language"]) || ogLang;
  const t = TEXT[lang];
  const o = TEXT[ogLang];
  const nameIn = (x) => (p && p.inviter_nickname ? p.inviter_nickname : x.someone);
  const name = esc(nameIn(t));

  const store = `https://play.google.com/store/apps/details?id=${PKG}` + (code ? `&referrer=${encodeURIComponent("invite=" + code)}` : "");
  const pageUrl = `https://${HOST}/i/${code || ""}` + (ogLang === "ko" ? "" : `?l=${ogLang}`);
  const intentUrl = code
    ? `intent://${HOST}/i/${code}#Intent;scheme=https;package=${PKG};S.browser_fallback_url=${encodeURIComponent(store)};end`
    : store;
  const os = platform(req.headers["user-agent"] || "");

  // 미리보기 문구와 이미지
  let ogTitle = o.ogTitle;
  let ogDesc = o.ogDesc;
  if (challenge) {
    ogTitle = o.ogChallenge(nameIn(o), p.app_label, p.days);
    ogDesc = o.ogRule(o.crit[p.criterion] || o.crit.fewer_opens, betText(o, p.bet));
  } else if (valid) {
    ogTitle = o.ogFriend(nameIn(o));
    ogDesc = o.ogFriendDesc;
  }
  const ogImage = valid && p.card ? `${SUPABASE_URL}/storage/v1/object/public/${p.card}` : `https://${HOST}/og.png`;

  // 카드 안 문구
  let label, lines, facts = "", cta;
  if (late) {
    label = t.from(name);
    lines = t[late];
    facts = `<p class="lead">${t.lateLead(name)}</p>`;
    cta = t.lateCta;
  } else if (challenge) {
    label = t.from(name);
    lines = [esc(p.app_label), t.line2];
    facts = `<dl class="facts">
      ${p.gathered > 1 ? `<div><dt>${t.gathered}</dt><dd>${t.people(esc(p.gathered))}</dd></div>` : ""}
      <div><dt>${t.period}</dt><dd>${t.days(esc(p.days))}</dd></div>
      <div><dt>${t.criterion}</dt><dd>${esc(t.crit[p.criterion] || t.crit.fewer_opens)}</dd></div>
      ${betText(t, p.bet) ? `<div><dt>${t.bet}</dt><dd>${t.loser(esc(betText(t, p.bet)))}</dd></div>` : ""}
    </dl>`;
    cta = t.join;
  } else if (valid) {
    label = t.friendLabel;
    lines = t.friend(name);
    cta = t.friendCta;
  } else {
    label = t.brand;
    lines = t.closed;
    facts = `<p class="lead">${t.closedLead}</p>`;
    cta = t.about;
  }

  let button, foot;
  if (os === "ios") {
    button = `<span class="btn off" aria-disabled="true">${t.ios}</span>`;
    foot = t.iosNote;
  } else if (os === "android") {
    button = `<a class="btn" href="${valid ? esc(intentUrl) : esc(store)}">${cta}</a>`;
    foot = valid ? t.androidNote : "";
  } else {
    button = `<a class="btn" href="${esc(store)}">${t.store}</a>`;
    foot = t.storeNote;
  }

  const html = `<!DOCTYPE html>
<html lang="${lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${esc(ogTitle)}</title>
<meta name="robots" content="noindex">
<meta name="theme-color" content="#ffffff">
<meta property="og:type" content="website">
<meta property="og:site_name" content="${o.brand}">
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
  <div class="brand">${t.brand}</div>
  <section class="card">
    <p class="label">${label}</p>
    <h1>${lines[0]}<br>${lines[1]}</h1>
    <img class="shimi" src="/img/shimi-cheer.webp" alt="" width="480" height="480">
  </section>
  ${facts}
  <section class="about">
    <h2>${t.head}</h2>
    <ol>
      ${t.points.map(([b, d]) => `<li><b>${b}</b><span>${d}</span></li>`).join("\n      ")}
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
  res.setHeader("Vary", "User-Agent, Accept-Language");
  // 이 페이지에는 스크립트가 없어요. 받은 글에 코드가 섞여 와도 실행되지 않게 막아요.
  res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
  res.setHeader("Content-Security-Policy",
    "default-src 'none'; style-src 'self' https://cdn.jsdelivr.net/gh/orioncactus/; font-src https://cdn.jsdelivr.net/gh/orioncactus/; img-src 'self' data:; form-action 'none'; base-uri 'none'; frame-ancestors 'none'");
  res.status(valid || !code ? 200 : 410).send(html);
};
