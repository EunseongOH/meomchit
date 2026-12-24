create extension if not exists pgtap with schema extensions;
begin;
select plan(25);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c','d']) n;
insert into profiles (id, nickname, under14) values (pg_temp.u('a'), '엄마곰', false), (pg_temp.u('b'), '아기곰', true), (pg_temp.u('d'), '이모곰', false);
create temp table i as select (create_invite(pg_temp.u('a'), 'friend')).code as a, (create_invite(pg_temp.u('b'), 'friend')).code as b;
create function pg_temp.ans(id uuid, by_user uuid, agree boolean, token text, phone text default 'h1') returns void language sql as $$
  select guardian_answer(id, by_user, agree, '김영희', '01012345678', phone, 'v1', token) $$;

create temp table r1 as select (guardian_ask('CODE1', 's1', 'ip')).id;
select is((select status from guardian_requests where id = (select id from r1)), 'pending', '부탁하면 답을 기다려요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 's1'), 'P0001', 'GUARDIAN_REQUIRED', '동의 전에는 가입할 수 없어요');
select throws_ok(format('select guardian_ask_inviter(%L, %L, %L)', (select id from r1), 'x', (select a from i)), 'P0001', 'GUARDIAN_CLOSED', '비밀 값이 틀리면 막혀요');
select throws_ok(format('select guardian_ask_inviter(%L, %L, %L)', (select id from r1), 's1', (select b from i)), 'P0001', 'GUARDIAN_CANNOT_ASK', '만 14세 미만에게는 부탁할 수 없어요');
select guardian_ask_inviter((select id from r1), 's1', (select a from i));
select guardian_ask_inviter((select id from r1), 's1', (select a from i));
select is((select count(*)::int from notify_queue where user_id = pg_temp.u('a') and type = 'guardian_asked'), 1, '초대한 사람에게 한 번만 알려요');
select throws_ok(format('select pg_temp.ans(%L, %L, true, %L)', (select id from r1), pg_temp.u('d'), 't0'), 'P0001', 'GUARDIAN_CLOSED', '부탁받지 않은 사람은 앱에서 답할 수 없어요');
select pg_temp.ans((select id from r1), pg_temp.u('a'), true, 't1');
select is((select status from guardian_requests where id = (select id from r1)), 'agreed', '보호자가 동의해요');
select throws_ok(format('select pg_temp.ans(%L, null, true, %L)', (select id from r1), 't2'), 'P0001', 'GUARDIAN_CLOSED', '한 번만 답해요');
select is(guardian_view('t1') ->> 'name', '김**', '이름은 일부만 보여줘요');
select is(guardian_view('t1') ->> 'phone', '010-****-5678', '번호는 일부만 보여줘요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 'x'), 'P0001', 'GUARDIAN_REQUIRED', '다른 휴대폰에서는 쓸 수 없어요');
select lives_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('c'), (select id from r1), 's1'), '동의를 받으면 가입해요');
select throws_ok(format('select guardian_claim(%L, %L, %L)', pg_temp.u('d'), (select id from r1), 's1'), 'P0001', 'GUARDIAN_REQUIRED', '한 동의로 한 계정만 만들어요');
insert into profiles (id, nickname, under14) values (pg_temp.u('c'), '새싹', true);

select is(guardian_cancel('t1'), pg_temp.u('c'), '취소하면 지울 계정을 알려줘요');
select account_delete(pg_temp.u('c'));
select ok(purge_account(pg_temp.u('c'), now() + interval '31 days'), '30일을 기다리지 않고 지워요');
select is((select count(*)::int from guardian_consents), 0, '보호자 번호도 함께 지워져요');

create temp table r2 as select (guardian_ask('CODE2', 's2', 'ip')).id;
select pg_temp.ans((select id from r2), null, true, 't3');
select guardian_undo((select id from r2));
select is((select status from guardian_requests where id = (select id from r2)), 'pending', '문자를 못 보냈으면 다시 답할 수 있어요');
select pg_temp.ans((select id from r2), null, false, null);
select is((select status from guardian_requests where id = (select id from r2)), 'refused', '거절할 수 있어요');

create temp table r3 as select (guardian_ask('CODE3', 's3', 'ip')).id;
insert into guardian_sms (phone_hash, request_id) select 'h9', gen_random_uuid() from generate_series(1, 5);
select throws_ok(format('select pg_temp.ans(%L, null, true, %L, %L)', (select id from r3), 't4', 'h9'), 'P0001', 'SMS_LIMIT', '한 번호로 보내는 문자 수를 막아요');
update guardian_requests set expires_at = now() - interval '1 minute' where id = (select id from r3);
select throws_ok(format('select pg_temp.ans(%L, null, true, %L)', (select id from r3), 't5'), 'P0001', 'GUARDIAN_CLOSED', '7일이 지나면 답할 수 없어요');
insert into guardian_requests (code, secret_hash, ip_hash) select 'X' || n, 's', 'many' from generate_series(1, 30) n;
select throws_ok($$ select guardian_ask('CODE4', 's', 'many') $$, 'P0001', 'REQUEST_COOLDOWN', '너무 많이 만들면 막아요');
select cleanup_guardian(now() + interval '40 days');
select is((select count(*)::int from guardian_requests), 0, '쓰지 않은 부탁은 지워요');

insert into guardian_requests (code, secret_hash, asked_user) values ('CODE5', 's', pg_temp.u('a'));
set local role authenticated;
select set_config('request.jwt.claim.sub', '00000000-0000-0000-0000-00000000000a', true);
select is((select count(*)::int from (select id from guardian_requests) q), 1, '나에게 온 부탁만 보여요');
select throws_ok('select code from guardian_requests', '42501', null, '링크는 앱에서 읽을 수 없어요');
select throws_ok('select guardian_phone from guardian_consents', '42501', null, '보호자 번호는 앱에서 읽을 수 없어요');

select * from finish();
rollback;
