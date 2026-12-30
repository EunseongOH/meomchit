create extension if not exists pgtap with schema extensions;
begin;
select plan(16);

-- 민지는 자정, 서준은 오전 4시, 하린은 뉴욕에서 오전 2시에 하루가 바뀌어요.
create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c']) n;
insert into profiles (id, nickname, day_start_min, tz) values
  (pg_temp.u('a'), '민지', 0, 'Asia/Seoul'), (pg_temp.u('b'), '서준', 240, 'Asia/Seoul'), (pg_temp.u('c'), '하린', 120, 'America/New_York');
insert into friendships values (pg_temp.u('a'), pg_temp.u('b')), (pg_temp.u('a'), pg_temp.u('c'));

create temp table t as select challenge_create(pg_temp.u('a'), 'group', array[pg_temp.u('b'), pg_temp.u('c')], 3, 'fewer_opens', null,
  'app.one', '앱', null, null) as id;
select is((select day_start_min || ' ' || tz from challenges where id = (select id from t)), '0 Asia/Seoul', '도전을 만들 때 만든 사람의 하루 시작 시간으로 정해져요');
create temp table l as select (challenge_link(pg_temp.u('a'), o.id, true)).code
  from (select challenge_open(pg_temp.u('a'), 7, 'fewer_opens', null, 'app.two', '앱', null, null) as id) o;
select is((invite_preview((select code from l)) ->> 'day_start_at')::timestamptz,
  ((now() at time zone 'Asia/Seoul')::date + 1)::timestamp at time zone 'Asia/Seoul', '참여하기 전에 하루가 바뀌는 시각을 알려요');

update profiles set day_start_min = 360 where id = pg_temp.u('a');
select challenge_respond(pg_temp.u('b'), (select id from t), true, 'app.one', '앱', null, null, '2026-12-19 10:00+00');
select challenge_respond(pg_temp.u('c'), (select id from t), true, 'app.one', '앱', null, null, '2026-12-19 10:00+00');
select challenge_start(pg_temp.u('a'), (select id from t), '2026-12-19 10:00+00');
select is((select starts_at from challenges where id = (select id from t)), '2026-12-19 15:00+00'::timestamptz, '만든 뒤에 설정을 바꿔도 처음 정한 자정에 시작해요');
select is((select ends_at from challenges where id = (select id from t)), '2026-12-22 15:00+00'::timestamptz, '3일 뒤 자정에 끝나요');
select is((select array_agg(distinct first_day) from challenge_members where challenge_id = (select id from t)), array['2026-12-20'::date], '첫 날짜는 모두 같아요');
select is((select array_agg(distinct day_start_min || ' ' || tz) from challenge_members where challenge_id = (select id from t)), array['0 Asia/Seoul'], '모두 같은 시각에 하루가 바뀌어요');

-- 오늘 하루만 풀기: 요청한 사람이 아니라 도전의 하루가 끝날 때까지
select start_challenges('2026-12-19 15:01+00');
create temp table r as select unlock_request(pg_temp.u('b'), (select id from t), 'app.one', 'unlock', 'today', null, '2026-12-20 03:00+00') as id;
select unlock_vote(pg_temp.u('a'), (select id from r), true, '2026-12-20 03:01+00');
select unlock_vote(pg_temp.u('c'), (select id from r), true, '2026-12-20 03:02+00');
select is((select grant_until from unlock_requests where id = (select id from r)), '2026-12-20 15:00+00'::timestamptz, '오늘 하루는 도전의 하루가 끝날 때까지예요');

-- 이 규칙 전에 시작한 도전은 요청한 사람의 하루를 그대로 써요
update challenges set day_start_min = null, tz = null where id = (select id from t);
create temp table r2 as select unlock_request(pg_temp.u('b'), (select id from t), 'app.one', 'unlock', 'today', null, '2026-12-21 03:00+00') as id;
select unlock_vote(pg_temp.u('a'), (select id from r2), true, '2026-12-21 03:01+00');
select unlock_vote(pg_temp.u('c'), (select id from r2), true, '2026-12-21 03:02+00');
select is((select grant_until from unlock_requests where id = (select id from r2)), '2026-12-21 19:00+00'::timestamptz, '전에 시작한 도전은 요청한 사람의 하루 그대로예요');

select is(day_key_at('2026-12-19 18:59+00', 'Asia/Seoul', 240), '2026-12-19'::date, '오전 4시 전은 어제예요');
select is(day_key_at('2026-12-19 19:00+00', 'Asia/Seoul', 240), '2026-12-20'::date, '오전 4시부터 오늘이에요');
select is(day_start_at('2027-03-14', 'America/New_York', 240), '2027-03-14 08:00+00'::timestamptz, '서머타임이 시작돼도 그 지역의 오전 4시예요');
select is(day_start_at('2027-03-13', 'America/New_York', 240), '2027-03-13 09:00+00'::timestamptz, '서머타임 전날도 오전 4시예요');
select ok(not has_function_privilege('authenticated', 'challenge_schedule(uuid, timestamptz)', 'execute'), '앱에서 직접 부를 수 없어요');

-- 만들 때 고른 시각
create temp table o as select challenge_open(pg_temp.u('c'), 7, 'fewer_opens', null, 'app.three', '앱', null, null, 210) as id;
select is((select day_start_min || ' ' || tz from challenges where id = (select id from o)), '210 America/New_York', '만들 때 고른 시각에, 만든 사람의 시간대로 정해져요');
update profiles set day_start_min = 0 where id = pg_temp.u('c');
select is((select day_start_min from challenges where id = (select id from o)), 210, '만든 뒤에 내 설정을 바꿔도 고른 시각 그대로예요');
select ok(not has_function_privilege('authenticated', 'challenge_open(uuid, int, text, text, text, text, int, numeric, int)', 'execute'), '만들기도 앱에서 직접 부를 수 없어요');

select * from finish();
rollback;
