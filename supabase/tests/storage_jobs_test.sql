create extension if not exists pgtap with schema extensions;
begin;
select plan(24);

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'), ('00000000-0000-0000-0000-00000000000c');
insert into profiles (id, nickname) values
  ('00000000-0000-0000-0000-00000000000a', '민지'), ('00000000-0000-0000-0000-00000000000b', '서준'),
  ('00000000-0000-0000-0000-00000000000c', '하린');
select register_device('00000000-0000-0000-0000-00000000000a', '10000000-0000-0000-0000-00000000000a', 'ta', 'android', '1.0');
select register_device('00000000-0000-0000-0000-00000000000b', '10000000-0000-0000-0000-00000000000b', 'tb', 'android', '1.0');
insert into friendships (user_a, user_b) values ('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b');
insert into challenges (id, kind, creator, days, criterion, status) values
  ('20000000-0000-0000-0000-000000000001', 'duel', '00000000-0000-0000-0000-00000000000a', 7, 'fewer_opens', 'active');
insert into challenge_members (challenge_id, user_id, accept, app_package, first_day) values
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000a', 'accepted', 'com.instagram.android', '2026-12-20'),
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000b', 'accepted', 'com.instagram.android', '2026-12-20');

-- 1. 꺼짐 알림. 서울 시각은 UTC보다 9시간 빨라요. 서준(b)은 계속 켜져 있고 민지(a)만 바꿔 봐요.
create function pg_temp.seen(p_a timestamptz, p_b timestamptz) returns void language sql as $$
  update devices set last_seen_at = case when user_id = '00000000-0000-0000-0000-00000000000a' then p_a else p_b end;
$$;
select pg_temp.seen('2026-12-21 03:00+00', '2026-12-21 04:30+00');
select is(detect_silent_devices('2026-12-21 04:30+00'), 0, '1시간 반 조용한 건 알리지 않아요');
select pg_temp.seen('2026-12-21 03:00+00', '2026-12-21 05:30+00');
select is(detect_silent_devices('2026-12-21 05:30+00'), 1, '낮에 2시간 넘게 조용하면 상대에게 알려요');
select is(detect_silent_devices('2026-12-21 05:45+00'), 0, '하루에 한 번만 알려요');
delete from notify_queue;

select pg_temp.seen('2026-12-21 13:00+00', '2026-12-21 13:00+00');
select is(detect_silent_devices('2026-12-21 18:00+00'), 0, '밤에 조용한 건 자는 시간이라 알리지 않아요');
select is(detect_silent_devices('2026-12-22 00:30+00'), 0, '아침 9시 반에도 아직 2시간이 안 지났어요');
select is(is_device_silent('00000000-0000-0000-0000-00000000000a', '2026-12-22 01:30+00'), true, '아침 8시부터 2시간이 넘으면 꺼진 것으로 봐요');

update devices set accessibility_on = false where user_id = '00000000-0000-0000-0000-00000000000a';
select is(detect_silent_devices('2026-12-21 18:00+00'), 1, '권한이 꺼진 건 밤에도 바로 알아요');
update notify_queue set send_after = '2026-12-21 23:00+00' where type = 'opponent_off';
update devices set accessibility_on = true, last_seen_at = '2026-12-21 22:50+00';
select is((select count(*)::int from notify_claim(100, '2026-12-21 23:01+00') where type = 'opponent_off'), 0,
  '아침에 보내기 전에 다시 켜졌으면 보내지 않아요');

select pg_temp.seen(now() - interval '5 hours', now());
select day_count('00000000-0000-0000-0000-00000000000a', '20000000-0000-0000-0000-000000000001', '2026-12-20', 3, 0, '10000000-0000-0000-0000-00000000000a');
select ok((select last_seen_at = now() from devices where user_id = '00000000-0000-0000-0000-00000000000a'), '횟수를 올리면 살아 있음 신호로 쳐요');

-- 2. 내 정보 내려받기
insert into export_requests (id, user_id) values ('30000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000a');
select is((select count(*)::int from export_claim(3, '2026-12-22 00:00+00')), 1, '기다리는 요청을 꺼내요');
select is((select count(*)::int from export_claim(3, '2026-12-22 00:01+00')), 0, '만드는 중이면 또 꺼내지 않아요');
select is((select count(*)::int from export_claim(3, '2026-12-22 00:11+00')), 1, '10분 넘게 멈췄으면 다시 꺼내요');
select export_finish('30000000-0000-0000-0000-000000000001', 'a/1.zip', '2026-12-22 00:12+00');
select is((select expires_at from export_requests), '2026-12-29 00:12+00'::timestamptz, '7일 동안 받을 수 있어요');
select is((select count(*)::int from notify_queue where type = 'export_ready'), 1, '준비되면 알려요');
select is(export_data('00000000-0000-0000-0000-00000000000a') #>> '{friends,0,nickname}', '서준', '친구 닉네임이 담겨요');
select is(export_data('00000000-0000-0000-0000-00000000000a') #>> '{challenges,0,my_days,0,opens}', '3', '내 도전 기록이 담겨요');
select ok(export_data('00000000-0000-0000-0000-00000000000a')::text not like '%"ta"%', '알림 토큰은 담지 않아요');
update export_requests set status = 'working', attempts = 5, claimed_at = '2026-12-22 00:00+00';
select export_claim(3, '2026-12-22 01:00+00');
select is((select status from export_requests), 'failed', '다섯 번 실패하면 그만해요');

-- 3. 탈퇴 30일 뒤 삭제
select account_delete('00000000-0000-0000-0000-00000000000a');
select is((select count(*)::int from accounts_to_purge()), 0, '탈퇴하고 30일 전에는 지우지 않아요');
select is(purge_account('00000000-0000-0000-0000-00000000000a'), false, '30일 전에는 불러도 지워지지 않아요');
select is(purge_account('00000000-0000-0000-0000-00000000000a', now() + interval '31 days'), true, '도전을 했던 계정도 지워져요');
select is((select count(*)::int from auth.users where id = '00000000-0000-0000-0000-00000000000a'), 0, '로그인 계정이 없어져요');
select is((select count(*)::int from challenge_members where challenge_id = '20000000-0000-0000-0000-000000000001'), 2,
  '상대의 지난 도전은 그대로 남아요');
select account_delete('00000000-0000-0000-0000-00000000000b');
select purge_account('00000000-0000-0000-0000-00000000000b', now() + interval '31 days');
select is((select count(*)::int from challenges), 0, '참가자가 모두 지워지면 도전도 지워요');

select * from finish();
rollback;
