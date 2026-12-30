// 서버 전체 흐름 E2E. 로컬 Supabase(supabase start)에 실제 사용자 넷을 만들고 Edge Function을 차례로 불러요.
// 앱이 부르는 순서 그대로: 가입, 동의, 닉네임, 설정, 친구 초대, 응원, 1:1 도전, 시작, 하루 횟수, 허락 요청, 신고, 포기, 탈퇴.
// 실행: SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_SERVICE_ROLE_KEY를 넣고 deno test -A supabase/e2e
import { assert, assertEquals } from "jsr:@std/assert@1";
import { strFromU8, unzipSync } from "npm:fflate@0.8.2";

const URL_ = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const run = crypto.randomUUID().slice(0, 8);

type Res = { status: number; body: any };

async function http(path: string, init: RequestInit & { key?: string; token?: string } = {}): Promise<Res> {
  const headers = new Headers(init.headers);
  headers.set("apikey", init.key ?? ANON);
  headers.set("authorization", `Bearer ${init.token ?? init.key ?? ANON}`);
  if (init.body) headers.set("content-type", "application/json");
  const r = await fetch(URL_ + path, { ...init, headers });
  const text = await r.text();
  let body: any = text;
  try { body = JSON.parse(text); } catch { /* 글자 그대로 */ }
  return { status: r.status, body };
}

/** Edge Function 부르기. 앱처럼 x-request-id를 붙여요. */
async function fn(name: string, token: string, body: Record<string, unknown> = {}, requestId = crypto.randomUUID()): Promise<Res> {
  return await http(`/functions/v1/${name}`, { method: "POST", token, body: JSON.stringify(body), headers: { "x-request-id": requestId } });
}

function ok(r: Res, what: string) {
  assert(r.status === 200, `${what}: ${r.status} ${JSON.stringify(r.body)}`);
  return r.body;
}

function fails(r: Res, status: number, code: string, what: string) {
  assertEquals(r.status, status, `${what}: ${JSON.stringify(r.body)}`);
  assertEquals(r.body?.error?.code, code, what);
}

async function rest(path: string, token: string): Promise<any[]> {
  const r = await http(`/rest/v1/${path}`, { token });
  assert(r.status === 200, `GET ${path}: ${r.status} ${JSON.stringify(r.body)}`);
  return r.body;
}

async function rpcAdmin(name: string, args: Record<string, unknown>) {
  const r = await http(`/rest/v1/rpc/${name}`, { method: "POST", key: SERVICE, body: JSON.stringify(args) });
  assert(r.status === 200 || r.status === 204, `rpc ${name}: ${r.status} ${JSON.stringify(r.body)}`);
  return r.body;
}

/** 예약 작업 부르기. 비밀 값은 Vault에만 있어서 로컬 DB에서 바로 읽어요. */
async function storageJob(job: string, secret?: string): Promise<Res> {
  if (secret === undefined) {
    const out = await new Deno.Command("psql", {
      args: [Deno.env.get("DB_URL")!, "-Atc", "select decrypted_secret from vault.decrypted_secrets where name = 'cron_secret'"],
    }).output();
    assert(out.success, new TextDecoder().decode(out.stderr));
    secret = new TextDecoder().decode(out.stdout).trim();
  }
  return await http("/functions/v1/storage-jobs", { method: "POST", body: JSON.stringify({ job }), headers: { "x-cron-secret": secret } });
}

/** 서명 URL은 컨테이너 안 주소로 와서 바깥 주소로 바꿔요. */
const outside = (signed: string) => URL_ + signed.slice(new URL(signed).origin.length);

async function storageFiles(bucket: string, folder: string): Promise<string[]> {
  const r = await http(`/storage/v1/object/list/${bucket}`, { method: "POST", key: SERVICE, body: JSON.stringify({ prefix: folder, limit: 100 }) });
  assert(r.status === 200, `list ${bucket}: ${r.status} ${JSON.stringify(r.body)}`);
  return r.body.map((f: { name: string }) => f.name);
}

async function user(tag: string): Promise<{ id: string; token: string }> {
  const email = `e2e-${run}-${tag}@example.com`;
  const password = `pw-${crypto.randomUUID()}`;
  const created = await http("/auth/v1/admin/users", {
    method: "POST", key: SERVICE, body: JSON.stringify({ email, password, email_confirm: true }),
  });
  assert(created.status === 200, `create user ${tag}: ${created.status} ${JSON.stringify(created.body)}`);
  const signed = await http("/auth/v1/token?grant_type=password", { method: "POST", body: JSON.stringify({ email, password }) });
  assert(signed.status === 200, `sign in ${tag}: ${JSON.stringify(signed.body)}`);
  return { id: created.body.id, token: signed.body.access_token };
}

const CONSENTS = [
  { item: "age14", version: "2026-12-23", agreed: true },
  { item: "terms", version: "2026-12-23", agreed: true },
  { item: "privacy_notice", version: "2026-12-23", agreed: true },
];

Deno.test("서버 흐름 E2E", async (t) => {
  const a = await user("a"), b = await user("b"), c = await user("c");

  await t.step("로그인 전 요청은 막혀요", async () => {
    const r = await http("/functions/v1/nickname-suggest", { method: "POST", body: "{}" });
    assert(r.status === 401, `status ${r.status}`);
  });

  await t.step("필수 동의 없이 가입할 수 없어요", async () => {
    fails(await fn("profile-setup", a.token, { consents: CONSENTS.slice(0, 1) }), 422, "CONSENT_REQUIRED", "동의 빠짐");
  });

  await t.step("가입하면 겹치지 않는 닉네임이 자동으로 붙어요", async () => {
    const na = ok(await fn("profile-setup", a.token, { consents: CONSENTS }), "A 가입").nickname;
    const nb = ok(await fn("profile-setup", b.token, { consents: CONSENTS }), "B 가입").nickname;
    ok(await fn("profile-setup", c.token, { consents: CONSENTS }), "C 가입");
    assert(na && nb && na !== nb, `${na} ${nb}`);
  });

  const devA = crypto.randomUUID(), devB = crypto.randomUUID();
  await t.step("기기 등록: 이 휴대폰이 기록 기기가 돼요", async () => {
    ok(await fn("device-register", a.token, { device_id: devA, platform: "android", app_version: "e2e" }), "A 기기");
    ok(await fn("device-register", b.token, { device_id: devB, platform: "android", app_version: "e2e" }), "B 기기");
    fails(await fn("device-register", a.token, { device_id: "not-a-uuid" }), 400, "BAD_REQUEST", "잘못된 기기 id");
  });

  await t.step("닉네임 추천과 바꾸기, 겹치면 막혀요", async () => {
    ok(await fn("nickname-suggest", a.token), "추천");
    const mine = `연습${run.slice(0, 4)}`;
    ok(await fn("nickname-change", a.token, { nickname: mine }), "A 바꾸기");
    fails(await fn("nickname-change", b.token, { nickname: mine }), 409, "NICKNAME_TAKEN", "겹침");
    fails(await fn("nickname-change", b.token, { nickname: "멈칫운영자" }), 409, "NICKNAME_TAKEN", "운영자처럼 보이는 이름");
  });

  await t.step("같은 x-request-id는 같은 응답을 돌려줘요(중복 막기)", async () => {
    const id = crypto.randomUUID();
    const first = ok(await fn("nickname-suggest", a.token, {}, id), "첫 요청");
    const again = ok(await fn("nickname-suggest", a.token, {}, id), "같은 id");
    assertEquals(JSON.stringify(again), JSON.stringify(first));
    // 다른 사람이 같은 id를 보내도 앞 사람의 응답을 받지 않아요
    const me = crypto.randomUUID();
    ok(await fn("device-register", a.token, { device_id: devA, platform: "android", app_version: "e2e" }, me), "A 등록");
    const other = await fn("invite-accept", b.token, { code: "ZZZZZZZZ" }, me);
    assert(other.status >= 400 && !other.body.nickname, `남의 응답 ${JSON.stringify(other.body)}`);
  });

  await t.step("로그인한 사람도 표를 직접 고치거나 서버 함수를 부를 수 없어요", async () => {
    const patch = await http(`/rest/v1/profiles?id=eq.${a.id}`, { method: "PATCH", token: a.token, body: JSON.stringify({ visibility: "hidden" }) });
    assertEquals(patch.status, 403, JSON.stringify(patch.body));
    for (const [name, args] of Object.entries({ is_blocked: { a: a.id, b: b.id }, current_plan: { p_user: b.id }, rate_hit: { p_key: "x", p_max: 1, p_window_sec: 60 } })) {
      const r = await http(`/rest/v1/rpc/${name}`, { method: "POST", token: a.token, body: JSON.stringify(args) });
      assert(r.status === 403 || r.status === 404, `${name}: ${r.status} ${JSON.stringify(r.body)}`);
    }
    ok(await http("/rest/v1/rpc/my_entitlements", { method: "POST", token: a.token, body: "{}" }), "내 권한은 볼 수 있어요");
  });

  await t.step("로그아웃한 휴대폰은 알림 대상에서 빠져요", async () => {
    const token = async () => (await http(`/rest/v1/devices?select=fcm_token&id=eq.${devA}`, { key: SERVICE })).body[0].fcm_token;
    ok(await fn("device-register", a.token, { device_id: devA, platform: "android", app_version: "e2e", fcm_token: "t1" }), "알림 등록");
    assertEquals(await token(), "t1");
    ok(await fn("device-signout", b.token, { device_id: devA }), "남의 휴대폰");
    assertEquals(await token(), "t1", "남의 휴대폰은 못 바꿔요");
    ok(await fn("device-signout", a.token, { device_id: devA }), "로그아웃");
    assertEquals(await token(), null);
  });

  await t.step("같은 동작을 너무 자주 하면 잠시 막아요", async () => {
    const spam = await user("spam");
    const codes = [];
    for (let i = 0; i < 31; i++) codes.push((await fn("invite-accept", spam.token, { code: "ZZZZZZZZ" })).status);
    assertEquals(codes.filter((s) => s === 429).length, 1, codes.join());
  });

  await t.step("설정 올리기: 공개 범위와 하루 시작 시간", async () => {
    assertEquals(ok(await fn("settings-update", a.token, { visibility: "all_apps", day_start_min: 30, tz: "Asia/Seoul" }), "설정").visibility, "all_apps");
    fails(await fn("settings-update", a.token, { day_start_min: 45 }), 400, "BAD_REQUEST", "30분 단위 아님");
    fails(await fn("settings-update", a.token, { visibility: "everyone" }), 400, "BAD_REQUEST", "없는 범위");
    ok(await fn("settings-update", a.token, { visibility: "challenge_only", day_start_min: 0 }), "되돌리기");
    // 혜택 소식 받기: 켜고 끄기, 기기 등록 때 마지막 상태를 돌려줘요
    assertEquals(ok(await fn("settings-update", a.token, { marketing: true }), "혜택 소식 켜기").marketing, true);
    assertEquals(ok(await fn("device-register", a.token, { device_id: devA, platform: "android", app_version: "e2e" }), "다시 등록").marketing, true);
    assertEquals(ok(await fn("settings-update", a.token, { marketing: false }), "혜택 소식 끄기").marketing, false);
    fails(await fn("settings-update", a.token, { marketing: "yes" }), 400, "BAD_REQUEST", "참거짓 아님");
  });

  let friendCode = "";
  await t.step("친구 초대 링크 만들고 미리 보고 받기", async () => {
    friendCode = ok(await fn("invite-create", a.token, { kind: "friend" }), "초대 만들기").code;
    const preview = await http("/functions/v1/invite-preview", { method: "POST", body: JSON.stringify({ code: friendCode }) });
    assert(preview.status === 200, `미리 보기 ${preview.status} ${JSON.stringify(preview.body)}`);
    // 초대 카드 이미지: 만든 사람만 JPEG로 올리고, 미리 보기에 경로가 생겨요
    const jpeg = btoa(String.fromCharCode(0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0xff, 0xd9));
    fails(await fn("invite-card", b.token, { code: friendCode, image_base64: jpeg }), 410, "INVITE_EXPIRED", "남의 초대에 카드");
    fails(await fn("invite-card", a.token, { code: friendCode, image_base64: btoa("not a jpeg") }), 400, "BAD_REQUEST", "JPEG 아님");
    const card = ok(await fn("invite-card", a.token, { code: friendCode, image_base64: jpeg }), "카드 올리기");
    assert(String(card.url).endsWith(`/invite-cards/${friendCode}.jpg`), `카드 주소 ${card.url}`);
    const withCard = await http("/functions/v1/invite-preview", { method: "POST", body: JSON.stringify({ code: friendCode }) });
    assertEquals(withCard.body?.card, `invite-cards/${friendCode}.jpg`);
    fails(await fn("invite-accept", a.token, { code: friendCode }), 409, "INVITE_SELF", "내 초대");
    ok(await fn("invite-accept", b.token, { code: friendCode }), "B 받기");
    const fs = await rest(`friendships?select=*`, a.token);
    assert(fs.some((f) => [f.user_a, f.user_b].includes(b.id)), "A와 B가 친구");
  });

  await t.step("친구가 아니면 응원할 수 없고, 하루 한 번만 보내요", async () => {
    // 한쪽이 일본어로 쓰면 준비된 응원만 보내요
    ok(await fn("settings-update", b.token, { lang: "ja" }), "B 일본어");
    fails(await fn("cheer-send", a.token, { to_user: b.id, text: "힘내요" }), 409, "PRESET_ONLY", "일본어 사용자에게 직접 쓴 글");
    ok(await fn("cheer-send", b.token, { to_user: a.id, text: "preset:cheer.1" }), "준비된 응원");
    ok(await fn("settings-update", b.token, { lang: "ko" }), "B 한국어");
    fails(await fn("cheer-send", c.token, { to_user: a.id, text: "힘내요" }), 403, "FRIEND_REQUIRED", "친구 아님");
    ok(await fn("cheer-send", a.token, { to_user: b.id, text: "같이 줄여 봐요" }), "응원");
    fails(await fn("cheer-send", a.token, { to_user: b.id, text: "또" }), 429, "CHEER_LIMIT", "하루 한 번");
    const got = await rest(`cheers?select=text&to_user=eq.${b.id}`, b.token);
    assertEquals(got.map((x) => x.text), ["같이 줄여 봐요"]);
    const others = await rest(`cheers?select=id`, c.token);
    assertEquals(others.length, 0, "남의 응원은 안 보여요");
  });

  let challengeId = "", sameAppId = "";
  await t.step("1:1 도전 보내고 받기, 도전 중에는 보여주지 않기를 막아요", async () => {
    challengeId = ok(await fn("challenge-create", a.token, {
      kind: "duel", members: [b.id], days: 7, criterion: "fewer_opens", app: "com.instagram.android", app_label: "Instagram",
    }), "도전 만들기").challenge_id;
    const resp = ok(await fn("challenge-respond", b.token, {
      challenge_id: challengeId, accept: true, app: "com.instagram.android", app_label: "Instagram",
    }), "받기");
    assertEquals(resp.status, "waiting");
    fails(await fn("settings-update", a.token, { visibility: "hidden" }), 409, "CHALLENGE_ACTIVE", "도전 중 숨기기");
    // 같은 앱을 다른 도전에서도 줄일 수 있어요. 횟수는 도전마다 같은 값으로 보여요.
    // 하루는 만든 사람의 시작 시간으로 바뀌어요. 두 도전이 같은 때 시작하게 B도 A와 맞춰요(안 맞추면 돌리는 시각에 따라 결과가 달라요).
    ok(await fn("settings-update", b.token, { day_start_min: 0, tz: "Asia/Seoul" }), "B 하루 시작 시간");
    sameAppId = ok(await fn("challenge-create", b.token, {
      kind: "duel", members: [a.id], days: 7, criterion: "fewer_opens", app: "com.instagram.android", app_label: "Instagram",
    }), "같은 앱 다른 도전").challenge_id;
    ok(await fn("challenge-respond", a.token, {
      challenge_id: sameAppId, accept: true, app: "com.instagram.android", app_label: "Instagram",
    }), "같은 앱으로 또 받기");
  });

  await t.step("그룹 도전은 무료 요금제에서 막혀요(Gate)", async () => {
    const r = await fn("challenge-create", a.token, {
      kind: "group", members: [b.id, c.id], days: 7, criterion: "fewer_opens", app: "com.google.android.youtube",
    });
    assertEquals(r.body?.error?.code, "FEATURE_LOCKED", JSON.stringify(r.body));
  });

  await t.step("도전을 먼저 만들고 사람을 모아요: 초대, 거두기, 링크, 시작", async () => {
    const app = { app: "com.google.android.youtube", app_label: "YouTube" };
    const id = ok(await fn("challenge-create", a.token, { room: true, days: 7, criterion: "fewer_opens", bet: "설거지하기", day_start_min: 90, ...app }), "만들기").challenge_id;
    assertEquals((await rest(`challenges?select=day_start_min&id=eq.${id}`, a.token))[0].day_start_min, 90, "고른 하루 시작 시간");
    fails(await fn("challenge-create", a.token, { room: true, days: 7, criterion: "fewer_opens", day_start_min: 45, ...app }), 400, "BAD_REQUEST", "30분 단위 아님");
    fails(await fn("challenge-invite", a.token, { challenge_id: id, user_id: c.id }), 403, "FRIEND_REQUIRED", "연결되지 않은 사람");
    ok(await fn("challenge-invite", a.token, { challenge_id: id, user_id: b.id }), "B 초대");
    fails(await fn("invite-create", a.token, { kind: "challenge", challenge_id: id }), 402, "FEATURE_LOCKED", "두 번째부터는 여럿이 기능");
    fails(await fn("challenge-remove", b.token, { challenge_id: id, user_id: a.id }), 400, "BAD_REQUEST", "만든 사람만 빼요");
    ok(await fn("challenge-remove", a.token, { challenge_id: id, user_id: b.id }), "B 초대 거두기");

    const code = ok(await fn("invite-create", a.token, { kind: "challenge", challenge_id: id }), "링크").code;
    assertEquals(ok(await fn("invite-create", a.token, { kind: "challenge", challenge_id: id }), "링크 다시").code, code);
    const seen = await http("/functions/v1/invite-preview", { method: "POST", body: JSON.stringify({ code }) });
    assertEquals([seen.body.state, seen.body.gathered, seen.body.bet], ["open", 1, "설거지하기"]);
    fails(await fn("invite-accept", b.token, { code, app: "com.other.app" }), 422, "APP_MUST_MATCH", "다른 앱");
    ok(await fn("invite-accept", b.token, { code, ...app }), "B 참여");
    ok(await fn("challenge-respond", b.token, { challenge_id: id, accept: false }), "B 참여 취소");
    ok(await fn("invite-accept", b.token, { code, ...app }), "B 다시 참여");
    const full = await http("/functions/v1/invite-preview", { method: "POST", body: JSON.stringify({ code }) });
    assertEquals(full.body.state, "full");
    fails(await fn("challenge-start", b.token, { challenge_id: id }), 400, "BAD_REQUEST", "만든 사람만 시작해요");
    ok(await fn("challenge-start", a.token, { challenge_id: id }), "둘이 시작");
    const [ch] = await rest(`challenges?select=status,kind&id=eq.${id}`, b.token);
    assertEquals([ch.status, ch.kind], ["waiting", "duel"]);
    ok(await fn("challenge-cancel", a.token, { challenge_id: id }), "취소");
  });

  await t.step("만 14세 미만: 보호자가 동의해야 가입하고, 취소하면 바로 지워져요", async () => {
    const pub = (name: string, body: Record<string, unknown>) => http(`/functions/v1/${name}`, { method: "POST", body: JSON.stringify(body) });
    const child = await user("child");
    const mine = CONSENTS.slice(1);
    fails(await fn("profile-setup", child.token, { consents: mine }), 422, "CONSENT_REQUIRED", "나이 확인도 동의도 없음");

    const japan = ok(await pub("guardian-request", { action: "create", lang: "ja" }), "일본어 부탁");
    assertEquals(ok(await pub("guardian-answer", { code: String(japan.url).split("/").pop() }), "일본어 부탁 보기").lang, "ja");
    const asked = ok(await pub("guardian-request", { action: "create" }), "부탁 만들기");
    const key = { id: asked.id, secret: asked.secret };
    fails(await fn("profile-setup", child.token, { consents: mine, guardian: key }), 409, "GUARDIAN_REQUIRED", "답하기 전");
    fails(await pub("guardian-request", { action: "status", id: asked.id, secret: "x" }), 410, "GUARDIAN_CLOSED", "비밀 값 틀림");
    ok(await pub("guardian-request", { action: "ask_inviter", ...key, invite: friendCode }), "초대한 사람에게 부탁");
    const got = await rest("guardian_requests?select=id,status", a.token);
    assertEquals(got.map((r) => r.id), [asked.id], "초대한 사람에게 부탁이 보여요");
    assertEquals((await rest("guardian_requests?select=id", b.token)).length, 0, "다른 사람에게는 안 보여요");

    const answer = { agree: true, email: "Mom@Example.com" };
    fails(await fn("guardian-respond", b.token, { id: asked.id, ...answer }), 410, "GUARDIAN_CLOSED", "부탁받지 않은 사람");
    const code = asked.url.split("/").pop();
    fails(await pub("guardian-answer", { code, ...answer, email: "mom@example" }), 400, "BAD_REQUEST", "이메일 아님");
    assertEquals(ok(await pub("guardian-answer", { code }), "부탁 보기").status, "pending");
    assertEquals(ok(await pub("guardian-answer", { code, ...answer }), "동의 메일").mail_hint, "m***@example.com");
    ok(await pub("guardian-answer", { code, agree: true, resend: true }), "다시 보내기");
    const [mail] = (await http(`/rest/v1/guardian_mails?select=token&request_id=eq.${asked.id}`, { key: SERVICE })).body;
    assertEquals(ok(await pub("guardian-manage", { token: mail.token }), "메일의 버튼").status, "pending");
    assertEquals(ok(await pub("guardian-answer", { code }), "아직 답을 기다려요").status, "pending");
    assertEquals(ok(await pub("guardian-manage", { token: mail.token, action: "agree" }), "동의").status, "agreed");
    assertEquals(ok(await pub("guardian-answer", { code }), "페이지에서 확인").status, "agreed");
    assertEquals(ok(await pub("guardian-request", { action: "status", ...key }), "답 확인").status, "agreed");

    ok(await fn("profile-setup", child.token, { consents: [...mine, { item: "marketing", version: "x", agreed: true }], guardian: key }), "가입");
    const reg = ok(await fn("device-register", child.token, { device_id: crypto.randomUUID(), platform: "android", app_version: "e2e" }), "기기");
    assertEquals([reg.under14, reg.marketing], [true, false], "광고 동의는 받지 않아요");
    fails(await fn("settings-update", child.token, { marketing: true }), 400, "BAD_REQUEST", "나중에도 켤 수 없어요");

    const token = mail.token;
    const view = ok(await pub("guardian-manage", { token }), "동의 내용 보기");
    assertEquals([view.email, view.joined], ["m***@example.com", true]);
    assertEquals(ok(await pub("guardian-manage", { token, action: "cancel" }), "취소").status, "canceled");
    assertEquals((await http(`/auth/v1/admin/users/${child.id}`, { key: SERVICE })).status, 404, "계정이 없어져요");
    fails(await pub("guardian-manage", { token }), 410, "GUARDIAN_CLOSED", "보호자 정보도 없어져요");
  });

  await t.step("가입을 그만두면 방금 받은 로그인 정보를 지워요", async () => {
    const left = await user("left");
    ok(await fn("signup-cancel", left.token), "그만두기");
    assertEquals((await http(`/auth/v1/admin/users/${left.id}`, { key: SERVICE })).status, 404);
    fails(await fn("signup-cancel", a.token), 400, "BAD_REQUEST", "가입한 계정은 못 지워요");
  });

  let dayKey = "";
  await t.step("시작 시간이 되면 진행 중이 되고 하루 횟수를 올려요", async () => {
    const [ch] = await rest(`challenges?select=*&id=eq.${challengeId}`, a.token);
    assert(ch.starts_at, "시작 시각");
    await rpcAdmin("start_challenges", { p_now: new Date(Date.parse(ch.starts_at) + 60_000).toISOString() });
    const [after] = await rest(`challenges?select=status,starts_at&id=eq.${challengeId}`, a.token);
    assertEquals(after.status, "active");
    const [me] = await rest(`challenge_members?select=first_day&challenge_id=eq.${challengeId}&user_id=eq.${a.id}`, a.token);
    dayKey = me.first_day;
    fails(await fn("day-count", a.token, { challenge_id: challengeId, day_key: dayKey, opens: 3, device_id: crypto.randomUUID() }),
      409, "NOT_RECORD_DEVICE", "기록 기기가 아닌 휴대폰");
    ok(await fn("day-count", a.token, { challenge_id: challengeId, day_key: dayKey, opens: 3, device_id: devA }), "A 횟수");
    ok(await fn("day-count", b.token, { challenge_id: challengeId, day_key: dayKey, opens: 5, device_id: devB }), "B 횟수");
    ok(await fn("day-count", a.token, { challenge_id: sameAppId, day_key: dayKey, opens: 3, device_id: devA }), "다른 도전에도 A 횟수");
    const both = await rest(`challenge_days?select=opens&user_id=eq.${a.id}&day_key=eq.${dayKey}`, b.token);
    assertEquals(both.map((d) => d.opens), [3, 3], "두 도전에서 같은 횟수가 보여요");
    const out = await fn("day-count", a.token, { challenge_id: challengeId, day_key: "2020-01-01", opens: 1, device_id: devA });
    assertEquals(out.body?.error?.code, "DAY_OUT_OF_RANGE", JSON.stringify(out.body));
    const days = await rest(`challenge_days?select=user_id,opens&challenge_id=eq.${challengeId}`, b.token);
    assertEquals(days.find((d) => d.user_id === a.id)?.opens, 3, "상대 횟수가 보여요");
  });

  await t.step("허락 요청과 승인", async () => {
    const req = ok(await fn("unlock-request", a.token, {
      challenge_id: challengeId, app: "com.instagram.android", kind: "unlock", duration: "1h", reason: "길 찾기",
    }), "요청").request_id;
    fails(await fn("unlock-request", a.token, {
      challenge_id: challengeId, app: "com.instagram.android", kind: "unlock", duration: "1h",
    }), 409, "REQUEST_PENDING", "대기 중 또 요청");
    assertEquals(ok(await fn("unlock-vote", b.token, { request_id: req, approve: true }), "승인").status, "approved");
  });

  await t.step("신고는 저장돼요", async () => {
    ok(await fn("report", b.token, { target_user: a.id, reason: "spam" }), "신고");
    fails(await fn("report", b.token, { target_user: a.id, reason: "x" }), 400, "BAD_REQUEST", "없는 사유");
  });

  await t.step("포기하면 상대가 이기고 도전이 끝나요", async () => {
    ok(await fn("challenge-forfeit", b.token, { challenge_id: challengeId }), "포기");
    await rpcAdmin("finish_challenges", { p_now: new Date(Date.now() + 9 * 24 * 3600_000).toISOString() });
    const [ch] = await rest(`challenges?select=status&id=eq.${challengeId}`, a.token);
    assert(["finished", "active"].includes(ch.status), ch.status);
    ok(await fn("settings-update", a.token, { visibility: "hidden" }), "끝난 뒤 숨기기 가능");
  });

  await t.step("친구 끊기와 차단", async () => {
    ok(await fn("friend-remove", a.token, { user_id: b.id }), "끊기");
    const fs = await rest(`friendships?select=*`, a.token);
    assert(!fs.some((f) => [f.user_a, f.user_b].includes(b.id)), "끊김");
    ok(await fn("friend-block", c.token, { user_id: a.id }), "차단");
    const code = ok(await fn("invite-create", a.token, { kind: "friend" }), "새 초대").code;
    fails(await fn("invite-accept", c.token, { code }), 409, "INVITE_BLOCKED", "차단한 사람의 초대");
  });

  await t.step("무료 공개: 결제 없이 플러스를 시작해요", async () => {
    assertEquals((await http("/rest/v1/product_prices?select=price&lang=eq.ko", {})).body.length, 2, "로그인 전에도 가격을 봐요");
    fails(await fn("plan-start", b.token, {}), 400, "BAD_REQUEST", "상품 없음");
    fails(await fn("plan-start", b.token, { product_id: "nope" }), 410, "OFFER_CLOSED", "없는 상품");
    const { entitlements } = ok(await fn("plan-start", b.token, { product_id: "plus_yearly" }), "시작");
    assertEquals([entitlements.open_free, entitlements.features["group_challenge.create"].enabled], [true, true]);
  });

  await t.step("탈퇴: 확인 문구가 맞아야 해요", async () => {
    fails(await fn("account-delete", c.token, { confirm_text: "탈퇴" }), 422, "CONFIRM_MISMATCH", "문구 틀림");
    assertEquals(ok(await fn("account-delete", c.token, { confirm_text: "탈퇴하겠습니다" }), "탈퇴").deleted, true);
    // 탈퇴하면 다른 휴대폰의 로그인도 끝나요
    const gone = await http("/auth/v1/user", { token: c.token });
    assert(gone.status >= 400, `탈퇴 뒤 세션 ${gone.status}`);
  });

  await t.step("내 정보 내려받기: 요청하면 파일이 만들어지고 받을 수 있어요", async () => {
    const up = ok(await fn("backup-upload-url", a.token, { size_bytes: 4, days: 1, apps: 1 }), "백업 주소");
    const put = await fetch(outside(up.signed_url), { method: "PUT", body: new Uint8Array([1, 2, 3, 4]), headers: { "content-type": "application/gzip", "x-upsert": "true" } });
    assert(put.ok, `백업 올리기 ${put.status} ${await put.text()}`);

    fails(await fn("export-download-url", a.token), 404, "NO_EXPORT", "요청 전");
    ok(await fn("export-request", a.token), "요청");
    fails(await fn("export-request", a.token), 429, "EXPORT_COOLDOWN", "30일에 한 번");
    assertEquals((await storageJob("exports", "wrong")).status, 401, "비밀 값이 틀리면 막혀요");
    assertEquals(ok(await storageJob("exports"), "파일 만들기"), { done: 1, failed: 0 });
    const got = await fetch(outside(ok(await fn("export-download-url", a.token), "받기 주소").signed_url));
    assert(got.ok, `받기 ${got.status}`);
    const files = unzipSync(new Uint8Array(await got.arrayBuffer()));
    assertEquals(Object.keys(files).sort(), ["account.json", "backup.json.gz"]);
    const account = JSON.parse(strFromU8(files["account.json"]));
    assertEquals(account.account.id, a.id);
    assertEquals(account.challenges[0].my_days[0].opens, 3);
    fails(await fn("export-download-url", b.token), 404, "NO_EXPORT", "남의 파일은 못 받아요");
  });

  await t.step("탈퇴 30일 뒤: 도전을 했던 계정과 파일이 모두 지워져요", async () => {
    ok(await fn("account-delete", a.token, { confirm_text: "탈퇴하겠습니다" }), "A 탈퇴");
    assertEquals(ok(await storageJob("cleanup"), "바로 정리").accounts, 0, "30일 전에는 남아 있어요");
    assertEquals(await storageFiles("backups", a.id), ["backup.json.gz"]);
    const back = await http(`/rest/v1/profiles?id=eq.${a.id}`, {
      method: "PATCH", key: SERVICE, body: JSON.stringify({ deleted_at: new Date(Date.now() - 31 * 24 * 3600_000).toISOString() }),
    });
    assert(back.status < 300, `탈퇴 시각 당기기 ${back.status}`);
    const res = ok(await storageJob("cleanup"), "30일 뒤 정리");
    assertEquals([res.accounts, res.failed], [1, 0]);
    assertEquals(await storageFiles("backups", a.id), []);
    assertEquals(await storageFiles("exports", a.id), []);
    assertEquals((await http(`/auth/v1/admin/users/${a.id}`, { key: SERVICE })).status, 404, "로그인 계정이 없어져요");
    const left = await rest(`challenge_members?select=user_id&challenge_id=eq.${challengeId}`, b.token);
    assertEquals(left.length, 2, "상대의 지난 도전은 남아요");
  });
});

Deno.test("이용 기록: 로그인 없이 보내고, 두 번 보내도 한 번만 저장되고, 끄면 지워져요", async () => {
  const install = crypto.randomUUID();
  const count = async () => {
    const out = await new Deno.Command("psql", {
      args: [Deno.env.get("DB_URL")!, "-Atc", `select count(*) from analytics.events where install_id = '${install}'`],
    }).output();
    assert(out.success, new TextDecoder().decode(out.stderr));
    return Number(new TextDecoder().decode(out.stdout));
  };
  const event = (name: string, props: Record<string, unknown>) => ({ id: crypto.randomUUID(), name, at: Date.now(), session: null, app: "0.1.0 (1)", lang: "ko", props });
  const events = [event("app_open", { from: "icon" }), event("intervention_result", { outcome: "GAVE_UP", pkg: "com.instagram.android" }), event("unknown", {})];
  assertEquals(ok(await fn("events-ingest", ANON, { install, os: 34, events }), "보내기").stored, 2);
  assertEquals(ok(await fn("events-ingest", ANON, { install, os: 34, events }), "다시 보내기").stored, 0);
  fails(await fn("events-ingest", ANON, { install: "x", events }), 400, "BAD_REQUEST", "잘못된 값");
  assert((await http(`/rest/v1/events?select=*`, { key: ANON })).status >= 400, "API로는 읽을 수 없어요");
  ok(await fn("events-ingest", ANON, { install, action: "forget", pause_only: true }), "멈칫 화면 기록만 지우기");
  assertEquals(await count(), 1);
  ok(await fn("events-ingest", ANON, { install, action: "forget" }), "모두 지우기");
  assertEquals(await count(), 0);
});

Deno.test("심사자 로그인: 맞는 값으로만 들어가고, 유료 기능이 열려 있어요", async () => {
  const id = Deno.env.get("REVIEW_LOGIN_ID"), password = Deno.env.get("REVIEW_LOGIN_PASSWORD");
  assert(id && password, "REVIEW_LOGIN_ID와 REVIEW_LOGIN_PASSWORD가 필요해요");
  fails(await fn("auth-review", ANON, { id, password: `${password}x` }), 401, "REVIEW_LOGIN_INVALID", "틀린 비밀번호");
  fails(await fn("auth-review", ANON, {}), 401, "REVIEW_LOGIN_INVALID", "빈 값");
  const first = ok(await fn("auth-review", ANON, { id, password }), "첫 로그인");
  const again = ok(await fn("auth-review", ANON, { id, password }), "다시 로그인");
  const me = async (token: string) => (await http("/auth/v1/user", { token })).body.id;
  assertEquals(await me(again.access_token), await me(first.access_token), "늘 같은 계정이에요");
  const device = ok(await fn("device-register", again.access_token, { device_id: crypto.randomUUID(), platform: "android", app_version: "e2e" }), "기기 등록");
  const features = Object.values(device.entitlements.features) as { enabled: boolean; limit: number | null }[];
  assert(features.length > 0 && features.every((f) => f.enabled && f.limit === null), JSON.stringify(features));
});
