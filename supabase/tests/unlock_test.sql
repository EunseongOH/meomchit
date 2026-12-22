create extension if not exists pgtap with schema extensions;
begin;
select plan(11);

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'),
  ('00000000-0000-0000-0000-00000000000c'), ('00000000-0000-0000-0000-00000000000d');
insert into profiles (id, nickname) values
  ('00000000-0000-0000-0000-00000000000a', '민지'), ('00000000-0000-0000-0000-00000000000b', '서준'),
  ('00000000-0000-0000-0000-00000000000c', '하린'), ('00000000-0000-0000-0000-00000000000d', '도윤');
insert into challenges (id, kind, creator, days, criterion, status, starts_at, ends_at) values
  ('20000000-0000-0000-0000-000000000001', 'group', '00000000-0000-0000-0000-00000000000a', 7, 'fewer_opens', 'active',
   '2026-12-19 19:00+00', '2026-12-26 19:00+00');
insert into challenge_members (challenge_id, user_id, accept, app_package)
select '20000000-0000-0000-0000-000000000001', id, 'accepted', 'com.instagram.android' from profiles;

select is(votes_needed(1), 1, '1:1은 상대 한 명');
select is(votes_needed(3), 2, '4명이면 나머지 3명 중 2명');
select is(votes_needed(5), 3, '6명이면 나머지 5명 중 3명');

create temp table r as select unlock_request('00000000-0000-0000-0000-00000000000a', '20000000-0000-0000-0000-000000000001',
  'com.instagram.android', 'unlock', '1h', '약속 확인', '2026-12-20 03:00+00') as id;
select is((select count(*)::int from notify_queue where type = 'unlock_request'), 3, '다른 참가자 모두에게 푸시');
select throws_ok($$ select unlock_request('00000000-0000-0000-0000-00000000000a', '20000000-0000-0000-0000-000000000001',
  'com.instagram.android', 'unlock', '1h', null, '2026-12-20 03:01+00') $$, 'P0001', 'REQUEST_PENDING', '기다리는 요청이 있으면 또 보낼 수 없어요');

select is(unlock_vote('00000000-0000-0000-0000-00000000000b', (select id from r), true, '2026-12-20 03:05+00'), 'pending', '한 명 허락은 아직이에요');
select is(unlock_vote('00000000-0000-0000-0000-00000000000c', (select id from r), true, '2026-12-20 03:06+00'), 'approved', '과반이면 허락돼요');
select is((select grant_until from unlock_requests where id = (select id from r)), '2026-12-20 04:06+00'::timestamptz, '1시간 허락');

create temp table r2 as select unlock_request('00000000-0000-0000-0000-00000000000b', '20000000-0000-0000-0000-000000000001',
  'com.instagram.android', 'unlock', 'today', null, '2026-12-20 05:00+00') as id;
select unlock_vote('00000000-0000-0000-0000-00000000000a', (select id from r2), false, '2026-12-20 05:01+00');
select is(unlock_vote('00000000-0000-0000-0000-00000000000c', (select id from r2), false, '2026-12-20 05:02+00'), 'denied',
  '허락이 과반에 닿을 수 없으면 거절이에요');
select throws_ok($$ select unlock_request('00000000-0000-0000-0000-00000000000b', '20000000-0000-0000-0000-000000000001',
  'com.instagram.android', 'unlock', '1h', null, '2026-12-20 05:30+00') $$, 'P0001', 'REQUEST_COOLDOWN', '거절되면 1시간 뒤에 다시 요청해요');

-- 밤에는 급하지 않은 알림을 아침 8시로 미뤄요(서울 23시 = 14시 UTC).
-- 테스트가 실제 시각에 따라 달라지지 않게 보낼 시각을 정해 둬요.
insert into notify_queue (user_id, type, payload, send_after) values ('00000000-0000-0000-0000-00000000000d', 'cheer', '{}', '2026-12-20 13:59+00');
select notify_claim(100, '2026-12-20 14:00+00');
select is((select send_after from notify_queue where type = 'cheer'), '2026-12-20 23:00+00'::timestamptz, '응원은 다음 날 아침 8시에 보내요');

select * from finish();
rollback;
