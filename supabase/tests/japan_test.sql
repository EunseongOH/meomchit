create extension if not exists pgtap with schema extensions;
begin;
select plan(11);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c']) n;
insert into profiles (id, nickname, lang) values (pg_temp.u('a'), '하루', 'ko'), (pg_temp.u('b'), 'はる', 'ja'), (pg_temp.u('c'), '바다', null);
insert into friendships (user_a, user_b) values (pg_temp.u('a'), pg_temp.u('b')), (pg_temp.u('a'), pg_temp.u('c'));

select throws_ok(format('select cheer_send(%L, %L, %L)', pg_temp.u('a'), pg_temp.u('b'), '힘내'), 'P0001', 'PRESET_ONLY', '일본어로 쓰는 사람에게는 직접 쓴 응원을 보낼 수 없어요');
select throws_ok(format('select cheer_send(%L, %L, %L)', pg_temp.u('b'), pg_temp.u('a'), 'がんばって'), 'P0001', 'PRESET_ONLY', '일본어로 쓰는 사람도 직접 쓴 응원을 보낼 수 없어요');
select throws_ok(format('select cheer_send(%L, %L, %L)', pg_temp.u('b'), pg_temp.u('a'), 'preset:bet.1'), 'P0001', 'PRESET_ONLY', '다른 종류의 표현은 쓸 수 없어요');
select lives_ok(format('select cheer_send(%L, %L, %L)', pg_temp.u('b'), pg_temp.u('a'), 'preset:cheer.1'), '준비된 응원은 보낼 수 있어요');
select lives_ok(format('select cheer_send(%L, %L, %L)', pg_temp.u('a'), pg_temp.u('c'), '힘내'), '다른 언어끼리는 직접 쓸 수 있어요');

create temp table ch as
  select challenge_open(pg_temp.u('a'), 7, 'fewer_opens', '설거지하기', 'app.x', 'X', null, null) as own,
         challenge_open(pg_temp.u('a'), 7, 'fewer_opens', 'preset:bet.1', 'app.y', 'Y', null, null) as preset;
select throws_ok(format('select challenge_invite(%L, %L, %L, true)', pg_temp.u('a'), (select own from ch), pg_temp.u('b')), 'P0001', 'PRESET_ONLY', '직접 쓴 내기에는 초대할 수 없어요');
select lives_ok(format('select challenge_invite(%L, %L, %L, true)', pg_temp.u('a'), (select preset from ch), pg_temp.u('b')), '준비된 내기에는 초대할 수 있어요');
select throws_ok(format('select challenge_open(%L, 7, %L, %L, %L, %L, null, null)', pg_temp.u('b'), 'fewer_opens', '皿洗い', 'app.z', 'Z'), 'P0001', 'PRESET_ONLY', '일본어로 쓰는 사람은 내기를 직접 쓸 수 없어요');

update challenge_members set accept = 'accepted', app_package = 'app.y', app_label = 'Y' where challenge_id = (select preset from ch) and user_id = pg_temp.u('b');
select throws_ok(format('insert into unlock_requests (id, challenge_id, requester, app_package, kind, duration, reason, expires_at) values (gen_random_uuid(), %L, %L, %L, %L, %L, %L, now())',
  (select preset from ch), pg_temp.u('a'), 'app.y', 'unlock', '1h', '급해요'), 'P0001', 'PRESET_ONLY', '해제 이유도 전하지 않아요');

select guardian_ask('CODEJ', 's', 'ip', 'ja');
select is((select lang from guardian_requests where code = 'CODEJ'), 'ja', '보호자 동의는 부탁한 언어를 기억해요');
select guardian_ask('CODEK', 's', 'ip');
select is((select lang from guardian_requests where code = 'CODEK'), 'ko', '언어가 없으면 한국어예요');

select * from finish();
rollback;
