create extension if not exists pgtap with schema extensions;
begin;
select plan(17);

-- 하린이 가족(민지)과도, 친구들(서준, 도윤)과도 유튜브를 같이 줄여요. 서연은 두 곳에 모두 있어요.
create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
create function pg_temp.c(n text) returns uuid language sql immutable as $$ select ('30000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c','d','e']) n;
insert into profiles (id, nickname) values
  (pg_temp.u('a'), '민지'), (pg_temp.u('b'), '서준'), (pg_temp.u('c'), '하린'), (pg_temp.u('d'), '도윤'), (pg_temp.u('e'), '서연');
insert into challenges (id, kind, creator, days, criterion, status, starts_at, ends_at) values
  (pg_temp.c('1'), 'group', pg_temp.u('c'), 7, 'fewer_opens', 'active', '2026-12-19 19:00+00', '2026-12-26 19:00+00'),
  (pg_temp.c('2'), 'group', pg_temp.u('c'), 14, 'fewer_opens', 'active', '2026-12-19 19:00+00', '2027-01-02 19:00+00');
insert into challenge_members (challenge_id, user_id, accept, app_package)
select pg_temp.c(x), pg_temp.u(y), 'accepted', 'app.yt' from (values ('1','c'),('1','a'),('1','e'),('2','c'),('2','b'),('2','e')) v(x, y);
create function pg_temp.ask(at timestamptz, dur text default '1h') returns uuid language sql as $$
  select unlock_request(pg_temp.u('c'), pg_temp.c('1'), 'app.yt', 'unlock', dur, null, at) $$;
create function pg_temp.sib(id uuid) returns uuid language sql as $$
  select q.id from unlock_requests q join unlock_requests r on r.ask_id = q.ask_id where r.id = $1 and q.id <> $1 $$;
create function pg_temp.live(at timestamptz) returns int language sql as $$
  select count(*)::int from unlock_requests where requester = pg_temp.u('c') and status = 'approved' and grant_until > at $$;

create temp table r1 as select pg_temp.ask('2026-12-20 03:00+00') as id;
select is((select count(*)::int from unlock_requests), 2, '한 번 요청하면 같은 앱을 줄이는 도전 모두에 가요');
select is((select count(*)::int from notify_queue where type = 'unlock_request'), 3, '두 곳에 모두 있는 사람에게는 한 번만 알려요');
select throws_ok($$ select unlock_request(pg_temp.u('c'), pg_temp.c('2'), 'app.yt', 'unlock', '1h', null, '2026-12-20 03:01+00') $$,
  'P0001', 'REQUEST_PENDING', '다른 도전에서 또 요청할 수 없어요');
select is(unlock_vote(pg_temp.u('a'), (select id from r1), true, '2026-12-20 03:05+00'), 'pending', '한 명 동의');
select is(unlock_vote(pg_temp.u('e'), (select id from r1), true, '2026-12-20 03:10+00'), 'approved', '첫 도전은 모두 동의');
select is(pg_temp.live('2026-12-20 03:11+00'), 0, '한 도전만 동의하면 아직 풀리지 않아요');
select is((select count(*)::int from unlock_votes where request_id = pg_temp.sib((select id from r1))), 1, '두 곳에 있는 사람의 답은 양쪽에 들어가요');
select is(unlock_vote(pg_temp.u('b'), pg_temp.sib((select id from r1)), true, '2026-12-20 05:00+00'), 'approved', '둘째 도전도 동의');
select is((select array_agg(distinct grant_until) from unlock_requests), array['2026-12-20 06:00+00'::timestamptz], '마지막 동의부터 1시간이에요');
select is((select count(*)::int from notify_queue where type = 'unlock_approved'), 1, '풀렸다는 알림은 한 번이에요');

-- 한 곳이 그대로 두기로 하면 모두 닫혀요
create temp table r2 as select pg_temp.ask('2026-12-20 08:00+00') as id;
select unlock_vote(pg_temp.u('b'), pg_temp.sib((select id from r2)), false, '2026-12-20 08:01+00');
select is((select array_agg(status order by status) from unlock_requests where created_at = '2026-12-20 08:00+00'), array['canceled', 'denied'], '한 곳이 거절하면 나머지도 닫혀요');
select throws_ok($$ select pg_temp.ask('2026-12-20 08:30+00') $$, 'P0001', 'REQUEST_COOLDOWN', '거절되면 어느 도전에서든 1시간 뒤에 요청해요');

-- 답이 없으면 한 번만 알리고 끝나요
create temp table r3 as select pg_temp.ask('2026-12-20 10:00+00') as id;
select is(expire_unlock_requests('2026-12-20 22:01+00'), 1, '취소 알림은 묶음마다 한 번이에요');

-- 도전 끝까지 풀면 먼저 끝나는 도전까지만
create temp table r4 as select pg_temp.ask('2026-12-21 03:00+00', 'until_end') as id;
select unlock_vote(pg_temp.u('e'), (select id from r4), true, '2026-12-21 03:01+00');
select unlock_vote(pg_temp.u('a'), (select id from r4), true, '2026-12-21 03:02+00');
select unlock_vote(pg_temp.u('b'), pg_temp.sib((select id from r4)), true, '2026-12-21 03:03+00');
select is((select grant_until from unlock_requests where id = (select id from r4)), '2026-12-26 19:00+00'::timestamptz, '먼저 끝나는 도전까지 풀려요');

-- 새 도전이 시작되면 풀어 둔 것이 끝나요
insert into challenges (id, kind, creator, days, criterion, status, starts_at, ends_at) values
  (pg_temp.c('3'), 'duel', pg_temp.u('d'), 7, 'fewer_opens', 'waiting', '2026-12-22 19:00+00', '2026-12-29 19:00+00');
insert into challenge_members (challenge_id, user_id, accept, app_package) values
  (pg_temp.c('3'), pg_temp.u('d'), 'accepted', 'app.yt'), (pg_temp.c('3'), pg_temp.u('c'), 'accepted', 'app.yt');
select is(pg_temp.live('2026-12-22 18:00+00'), 2, '시작 전까지는 풀려 있어요');
update challenges set status = 'active' where id = pg_temp.c('3');
select is(pg_temp.live('2026-12-22 19:01+00'), 0, '새 도전이 시작되면 다시 제한돼요');

-- 기기가 꺼진 것 같을 때 같은 두 사람 사이에서는 한 번만 알려요(서연은 하린과 두 도전)
select detect_silent_devices('2026-12-23 03:00+00');
select is((select count(*)::int from notify_queue where type = 'opponent_off' and user_id = pg_temp.u('e') and payload ->> 'actor_id' = pg_temp.u('c')::text), 1, '꺼짐 알림은 한 번이에요');

select * from finish();
rollback;
