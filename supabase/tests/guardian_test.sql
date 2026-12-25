create extension if not exists pgtap with schema extensions;
begin;
select plan(38);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c','d']) n;
insert into profiles (id, nickname, under14) values (pg_temp.u('a'), '엄마곰', false), (pg_temp.u('b'), '아기곰', true), (pg_temp.u('d'), '이모곰', false);
create temp table i as select (create_invite(pg_temp.u('a'), 'friend')).code as a, (create_invite(pg_temp.u('b'), 'friend')).code as b;
-- 동의 메일 준비하기
create function pg_temp.mail(id uuid, by_user uuid, token text, hash text default 'h1', email text default 'mom@naver.com') returns text language sql as $$
  select guardian_mail_start(id, by_user, '김영희', email, hash, 'v1', token) ->> 'token' $$;

create temp table r1 as select (guardian_ask('CODE1', 's1', 'ip')).id;
select is((select status from guardian_requests where id = (select id from r1)), 'pending', '부탁하면 답을 기다려요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 's1'), 'P0001', 'GUARDIAN_REQUIRED', '동의 전에는 가입할 수 없어요');
select throws_ok(format('select guardian_ask_inviter(%L, %L, %L)', (select id from r1), 'x', (select a from i)), 'P0001', 'GUARDIAN_CLOSED', '비밀 값이 틀리면 막혀요');
select throws_ok(format('select guardian_ask_inviter(%L, %L, %L)', (select id from r1), 's1', (select b from i)), 'P0001', 'GUARDIAN_CANNOT_ASK', '만 14세 미만에게는 부탁할 수 없어요');
select guardian_ask_inviter((select id from r1), 's1', (select a from i));
select guardian_ask_inviter((select id from r1), 's1', (select a from i));
select is((select count(*)::int from notify_queue where user_id = pg_temp.u('a') and type = 'guardian_asked'), 1, '초대한 사람에게 한 번만 알려요');
select throws_ok(format('select pg_temp.mail(%L, %L, %L)', (select id from r1), pg_temp.u('d'), 't0'), 'P0001', 'GUARDIAN_CLOSED', '부탁받지 않은 사람은 앱에서 답할 수 없어요');
select is(pg_temp.mail((select id from r1), pg_temp.u('a'), 't1'), 't1', '동의 메일을 준비해요');
select is(guardian_mail_done((select id from r1), true), 'm***@naver.com', '보낸 주소는 일부만 보여줘요');
select is((select status from guardian_requests where id = (select id from r1)), 'pending', '메일을 보낸 것만으로는 동의가 아니에요');
select is(pg_temp.mail((select id from r1), null, 't1b'), 't1', '같은 곳에 다시 보내면 앞 메일의 버튼도 쓸 수 있어요');
select is(pg_temp.mail((select id from r1), null, 't1c', 'h2', 'dad@naver.com'), 't1c', '주소가 바뀌면 버튼의 링크도 바뀌어요');
select throws_ok($$ select guardian_decide('t1', true) $$, 'P0001', 'GUARDIAN_CLOSED', '바꾸기 전 메일로는 동의할 수 없어요');
select is(guardian_view('t1c') ->> 'status', 'pending', '버튼을 누르기 전에는 답을 기다려요');
select is(guardian_decide('t1c', true), 'agreed', '메일의 버튼으로 동의하면 끝나요');
select is((select status || coalesce(mail_hint, '') from guardian_requests where id = (select id from r1)), 'agreed', '부탁한 휴대폰에도 동의로 보여요');
select is(guardian_decide('t1c', true), 'agreed', '두 번 눌러도 괜찮아요');
select throws_ok($$ select guardian_decide('t1c', false) $$, 'P0001', 'GUARDIAN_CLOSED', '동의한 뒤에는 취소하기로만 되돌려요');
select throws_ok(format('select pg_temp.mail(%L, null, %L)', (select id from r1), 't2'), 'P0001', 'GUARDIAN_CLOSED', '끝난 부탁에는 답할 수 없어요');
select is(guardian_view('t1c') ->> 'name', '김**', '이름은 일부만 보여줘요');
select is(guardian_view('t1c') ->> 'email', 'd***@naver.com', '이메일은 일부만 보여줘요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 'x'), 'P0001', 'GUARDIAN_REQUIRED', '다른 휴대폰에서는 쓸 수 없어요');
select lives_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 's1'), '동의를 받으면 가입해요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('d'), (select id from r1), 's1'), 'P0001', 'GUARDIAN_REQUIRED', '한 동의로 한 계정만 만들어요');
insert into profiles (id, nickname, under14) values (pg_temp.u('c'), '새싹', true);

select is(guardian_cancel('t1c'), pg_temp.u('c'), '취소하면 지울 계정을 알려줘요');
select account_delete(pg_temp.u('c'));
select ok(purge_account(pg_temp.u('c'), now() + interval '31 days'), '30일을 기다리지 않고 지워요');
select is((select count(*)::int from guardian_consents), 0, '보호자 이메일도 함께 지워져요');

create temp table r2 as select (guardian_ask('CODE2', 's2', 'ip')).id;
select pg_temp.mail((select id from r2), null, 't3');
select guardian_mail_done((select id from r2), false);
select is((select count(*)::int from guardian_mails), 0, '메일을 못 보냈으면 이름과 주소를 지워요');
select pg_temp.mail((select id from r2), null, 't3');
select is(guardian_decide('t3', false), 'refused', '메일의 버튼에서 거절할 수 있어요');
create temp table r2b as select (guardian_ask('CODE2B', 's2', 'ip')).id;
select pg_temp.mail((select id from r2b), null, 't3b');
select guardian_refuse((select id from r2b), null);
select is((select status from guardian_requests where id = (select id from r2b)), 'refused', '페이지에서 거절할 수 있어요');
select is((select count(*)::int from guardian_mails), 0, '거절하면 이름과 주소를 지워요');

create temp table r3 as select (guardian_ask('CODE3', 's3', 'ip')).id;
insert into guardian_mail_log (email_hash, request_id) select 'h9', gen_random_uuid() from generate_series(1, 5);
select throws_ok(format('select pg_temp.mail(%L, null, %L, %L)', (select id from r3), 't4', 'h9'), 'P0001', 'MAIL_LIMIT', '한 주소로 보내는 메일 수를 막아요');
select pg_temp.mail((select id from r3), null, 't5', 'h5');
update guardian_requests set expires_at = now() - interval '1 minute' where id = (select id from r3);
select throws_ok($$ select guardian_decide('t5', true) $$, 'P0001', 'GUARDIAN_CLOSED', '7일이 지나면 동의할 수 없어요');
insert into guardian_requests (code, secret_hash, ip_hash) select 'X' || n, 's', 'many' from generate_series(1, 30) n;
select throws_ok($$ select guardian_ask('CODE4', 's', 'many') $$, 'P0001', 'REQUEST_COOLDOWN', '너무 많이 만들면 막아요');
select cleanup_guardian();
select is((select count(*)::int from guardian_mails), 0, '기간이 지난 메일은 지워요');
select cleanup_guardian(now() + interval '40 days');
select is((select count(*)::int from guardian_requests), 0, '쓰지 않은 부탁은 지워요');

insert into guardian_requests (code, secret_hash, asked_user) values ('CODE5', 's', pg_temp.u('a'));
set local role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', true);
select is((select count(*)::int from (select id from guardian_requests) q), 1, '나에게 온 부탁만 보여요');
select throws_ok('select code from guardian_requests', '42501', null, '링크는 앱에서 읽을 수 없어요');
select throws_ok('select guardian_email from guardian_mails', '42501', null, '보호자 이메일은 앱에서 읽을 수 없어요');

select * from finish();
rollback;
