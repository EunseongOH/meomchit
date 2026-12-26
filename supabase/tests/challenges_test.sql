create extension if not exists pgtap with schema extensions;
begin;
select plan(18);

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'), ('00000000-0000-0000-0000-00000000000c');
insert into profiles (id, nickname, record_device_id) values
  ('00000000-0000-0000-0000-00000000000a', '민지', '10000000-0000-0000-0000-00000000000a'),
  ('00000000-0000-0000-0000-00000000000b', '서준', '10000000-0000-0000-0000-00000000000b'),
  ('00000000-0000-0000-0000-00000000000c', '하린', null);
insert into friendships values ('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b');

select throws_ok($$ select challenge_create('00000000-0000-0000-0000-00000000000a', 'duel', array['00000000-0000-0000-0000-00000000000c']::uuid[],
  3, 'fewer_opens', null, 'com.instagram.android', '인스타그램', null, null) $$, 'P0001', 'FRIEND_REQUIRED', '친구가 아니면 도전할 수 없어요');

create temp table t as select challenge_create('00000000-0000-0000-0000-00000000000a', 'duel',
  array['00000000-0000-0000-0000-00000000000b']::uuid[], 3, 'fewer_opens', '커피', 'com.instagram.android', '인스타그램', null, null) as id;
select is((select status from challenges where id = (select id from t)), 'sent', '도전을 보내요');

select lives_ok($$ select challenge_create('00000000-0000-0000-0000-00000000000a', 'duel', array['00000000-0000-0000-0000-00000000000b']::uuid[],
  3, 'fewer_opens', null, 'com.instagram.android', '인스타그램', null, null) $$, '같은 앱으로 도전을 더 만들 수 있어요');

select throws_ok(format($$ select challenge_respond('00000000-0000-0000-0000-00000000000b', %L, true, 'com.google.android.youtube', '유튜브', null, null) $$, (select id from t)),
  'P0001', 'GOAL_REQUIRED', '다른 앱을 고르면 하루 목표가 필요해요');

select lives_ok(format($$ select challenge_respond('00000000-0000-0000-0000-00000000000b', %L, true, 'com.instagram.android', '인스타그램', null, null, '2026-12-19 03:00+00') $$, (select id from t)),
  '같은 앱으로 수락해요');
select is((select status from challenges where id = (select id from t)), 'waiting', '모두 수락하면 시작을 기다려요');
select is((select starts_at from challenges where id = (select id from t)), '2026-12-19 19:00+00'::timestamptz,
  '다음 하루 시작(서울 오전 4시)에 시작해요');

select is(start_challenges('2026-12-19 19:01+00') > 0, true, '시작 시각이 지나면 시작해요');
select is((select first_day from challenge_members where challenge_id = (select id from t) and user_id = '00000000-0000-0000-0000-00000000000a'),
  '2026-12-20'::date, '첫 날짜 키는 시작한 날이에요');

select throws_ok(format($$ select day_count('00000000-0000-0000-0000-00000000000a', %L, '2026-12-20', 5, 0, '10000000-0000-0000-0000-0000000000ff') $$, (select id from t)),
  'P0001', 'NOT_RECORD_DEVICE', '기록 기기가 아니면 받지 않아요');
select throws_ok(format($$ select day_count('00000000-0000-0000-0000-00000000000a', %L, '2026-12-23', 5, 0, '10000000-0000-0000-0000-00000000000a') $$, (select id from t)),
  'P0001', 'DAY_OUT_OF_RANGE', '도전 기간 밖의 날은 받지 않아요');

select day_count('00000000-0000-0000-0000-00000000000a', (select id from t), d, n, 0, '10000000-0000-0000-0000-00000000000a')
from (values ('2026-12-20'::date, 4), ('2026-12-21'::date, 3), ('2026-12-22'::date, 2)) v(d, n);
select day_count('00000000-0000-0000-0000-00000000000a', (select id from t), '2026-12-22', 1, 0, '10000000-0000-0000-0000-00000000000a');
select is((select opens from challenge_days where challenge_id = (select id from t) and user_id = '00000000-0000-0000-0000-00000000000a' and day_key = '2026-12-22'),
  2, '기록을 초기화해서 적은 값이 와도 이미 올라온 횟수는 줄지 않아요');
select day_count('00000000-0000-0000-0000-00000000000b', (select id from t), d, n, 0, '10000000-0000-0000-0000-00000000000b')
from (values ('2026-12-20'::date, 6), ('2026-12-21'::date, 6)) v(d, n);

select is(finish_challenges('2026-12-22 18:00+00'), 0, '마지막 날이 끝나고 6시간 전에는 판정하지 않아요');
select is(finish_challenges('2026-12-23 02:00+00'), 1, '6시간이 지나면 판정해요');
-- 민지: 4+3+2=9, 서준: 이틀 평균 6으로 하루를 채워 18
select results_eq(format($$ select user_id::text, rank from challenge_members where challenge_id = %L order by rank $$, (select id from t)),
  $$ values ('00000000-0000-0000-0000-00000000000a', 1), ('00000000-0000-0000-0000-00000000000b', 2) $$,
  '덜 연 사람이 이겨요(같은 날은 가장 큰 값, 없는 날은 평균으로 채움)');

create temp table lc as select challenge_create('00000000-0000-0000-0000-00000000000b', 'duel', '{}'::uuid[], 7, 'fewer_opens', '밥 사기',
  'com.google.android.youtube', '유튜브', null, null) as id;
create temp table li as select (create_invite('00000000-0000-0000-0000-00000000000b', 'challenge', (select id from lc), 1)).code;
select is(invite_preview((select code from li)) ->> 'app_label', '유튜브', '링크 도전 미리 보기에 앱 이름이 있어요');

update profiles set tz = 'Mars/Base' where id = '00000000-0000-0000-0000-00000000000a';
select is((select tz from profiles where id = '00000000-0000-0000-0000-00000000000a'), 'Asia/Seoul', '모르는 시간대는 저장하지 않아요');
update profiles set tz = 'America/New_York' where id = '00000000-0000-0000-0000-00000000000a';
select is((select tz from profiles where id = '00000000-0000-0000-0000-00000000000a'), 'America/New_York', '아는 시간대는 바꿔요');

select * from finish();
rollback;
