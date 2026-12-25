create extension if not exists pgtap with schema extensions;
begin;
select plan(38);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a','b','c','d','e']) n;
insert into profiles (id, nickname) values
  (pg_temp.u('a'), '민지'), (pg_temp.u('b'), '서준'), (pg_temp.u('c'), '하린'), (pg_temp.u('d'), '지훈'), (pg_temp.u('e'), '서연');
insert into friendships values (pg_temp.u('a'), pg_temp.u('b')), (pg_temp.u('a'), pg_temp.u('c'));

create function pg_temp.open(app text, crit text default 'fewer_opens') returns uuid language sql as $$
  select challenge_open(pg_temp.u('a'), 7, crit, '설거지하기', app, app, case when crit = 'goal_days' then 5 end, null) $$;
create function pg_temp.st(id uuid) returns text language sql as $$ select kind || ' ' || status from challenges where challenges.id = $1 $$;
-- 한 사람에게 보내기
create temp table r1 as select pg_temp.open('app.one') as id;
select is((select accept || ' ' || via from challenge_members where challenge_id = (select id from r1)), 'accepted maker', '도전을 먼저 만들어요');
select throws_ok(format('select challenge_start(%L, %L)', pg_temp.u('a'), (select id from r1)), 'P0001', 'NOT_ENOUGH_MEMBERS', '혼자서는 시작할 수 없어요');
select throws_ok(format('select challenge_invite(%L, %L, %L, true)', pg_temp.u('a'), (select id from r1), pg_temp.u('d')), 'P0001', 'FRIEND_REQUIRED', '연결된 사람만 바로 초대해요');
select lives_ok(format('select challenge_invite(%L, %L, %L, false)', pg_temp.u('a'), (select id from r1), pg_temp.u('b')), '첫 사람은 누구나 초대해요');
select throws_ok(format('select challenge_invite(%L, %L, %L, false)', pg_temp.u('a'), (select id from r1), pg_temp.u('c')), 'P0001', 'FEATURE_LOCKED', '두 번째부터는 여럿이 기능이 필요해요');
select throws_ok(format('select challenge_link(%L, %L, false)', pg_temp.u('a'), (select id from r1)), 'P0001', 'FEATURE_LOCKED', '초대한 사람이 있으면 링크도 같아요');
select throws_ok(format($$select challenge_respond(%L, %L, true, 'app.other', '다른 앱', 5, null)$$, pg_temp.u('b'), (select id from r1)), 'P0001', 'APP_MUST_MATCH', '횟수로 겨룰 때는 같은 앱만 돼요');
select challenge_respond(pg_temp.u('b'), (select id from r1), true, 'app.one', '앱', null, null);
select is(pg_temp.st((select id from r1)), 'group sent', '방금 초대했으면 잠시 기다려요');
select expire_challenge_invites(now() + interval '11 minutes');
select is(pg_temp.st((select id from r1)), 'duel waiting', '모두 답하면 저절로 시작하고, 둘이면 1:1이에요');

-- 초대를 거두면 다른 사람을 초대할 수 있어요
create temp table r2 as select pg_temp.open('app.two') as id;
select challenge_invite(pg_temp.u('a'), (select id from r2), pg_temp.u('b'), false);
select challenge_remove(pg_temp.u('a'), (select id from r2), pg_temp.u('b'));
select is((select count(*)::int from notify_queue where user_id = pg_temp.u('b') and type in ('challenge_received', 'challenge_removed')
  and payload ->> 'challenge_id' = (select id::text from r2)), 0, '답하기 전에 거두면 알리지 않아요');
select lives_ok(format('select challenge_invite(%L, %L, %L, false)', pg_temp.u('a'), (select id from r2), pg_temp.u('c')), '거둔 자리에 다른 사람을 초대해요');

-- 목록과 링크를 섞어서 여럿이
create temp table r3 as select pg_temp.open('app.three') as id;
select challenge_invite(pg_temp.u('a'), (select id from r3), pg_temp.u('b'), true);
select challenge_invite(pg_temp.u('a'), (select id from r3), pg_temp.u('c'), true);
create temp table l3 as select (challenge_link(pg_temp.u('a'), (select id from r3), true)).code;
select is((challenge_link(pg_temp.u('a'), (select id from r3), true)).code, (select code from l3), '도전 하나에 링크는 하나예요');
select is(invite_preview((select code from l3)) ->> 'gathered', '1', '미리 보기에 모인 사람 수가 있어요');
select accept_invite(pg_temp.u('b'), (select code from l3), 'app.three', '앱');
select is((select via || ' ' || accept from challenge_members where challenge_id = (select id from r3) and user_id = pg_temp.u('b')), 'invite accepted', '목록과 링크로 모두 받아도 한 자리예요');
select lives_ok(format($$select accept_invite(%L, %L, 'app.three', '앱')$$, pg_temp.u('b'), (select code from l3)), '이미 참여했으면 링크를 다시 열어도 괜찮아요');
select accept_invite(pg_temp.u('d'), (select code from l3), 'app.three', '앱');
select is((select via from challenge_members where challenge_id = (select id from r3) and user_id = pg_temp.u('d')), 'link', '링크로 참여해요');
select ok(is_friend(pg_temp.u('a'), pg_temp.u('d')), '만든 사람과는 연결돼요');
select ok(not is_friend(pg_temp.u('b'), pg_temp.u('d')), '참여한 사람끼리는 저절로 연결되지 않아요');
select challenge_respond(pg_temp.u('c'), (select id from r3), false, null, null, null, null);
select is(pg_temp.st((select id from r3)), 'group sent', '링크를 보냈으면 만든 사람이 시작할 때까지 기다려요');
select is(challenge_taken((select id from r3)), 3, '거절한 사람은 자리를 차지하지 않아요');
select accept_invite(pg_temp.u('c'), (select code from l3), 'app.three', '앱');
select is(challenge_taken((select id from r3)), 4, '거절했어도 링크로 다시 참여해요');
select challenge_respond(pg_temp.u('c'), (select id from r3), false, null, null, null, null);
select is((select accept from challenge_members where challenge_id = (select id from r3) and user_id = pg_temp.u('c')), 'declined', '참여한 뒤에도 시작 전이면 취소해요');
select challenge_remove(pg_temp.u('a'), (select id from r3), pg_temp.u('d'));
select throws_ok(format($$select accept_invite(%L, %L, 'app.three', '앱')$$, pg_temp.u('d'), (select code from l3)), 'P0001', 'INVITE_CANCELED', '뺀 사람은 링크로 다시 들어올 수 없어요');
insert into blocks values (pg_temp.u('e'), pg_temp.u('b'));
select ok(challenge_has_blocked(pg_temp.u('e'), (select id from r3)), '내가 차단한 사람이 있으면 알려요');
select ok(not challenge_has_blocked(pg_temp.u('b'), (select id from r3)), '차단당한 사람에게는 알리지 않아요');
select accept_invite(pg_temp.u('e'), (select code from l3), 'app.three', '앱');

-- 시작을 잊었을 때
select expire_challenge_invites(now() + interval '25 hours');
select expire_challenge_invites(now() + interval '26 hours');
select is((select array_agg(payload ->> 'count') from notify_queue where type = 'challenge_ready' and payload ->> 'challenge_id' = (select id::text from r3)),
  array['3'], '하루가 지나면 한 번만 알려요');
select expire_challenge_invites(now() + interval '7 days 1 minute');
select is(pg_temp.st((select id from r3)), 'group waiting', '7일이 되면 모인 사람끼리 시작해요');
select is(pg_temp.st((select id from r2)), 'group canceled', '아무도 모이지 않았으면 취소해요');
select is(invite_preview((select code from l3)) ->> 'state', 'started', '늦게 열면 이미 시작했다고 알려요');
delete from blocks;
delete from friendships where user_b = pg_temp.u('d') or user_a = pg_temp.u('d');
select throws_ok(format($$select accept_invite(%L, %L, 'app.three', '앱')$$, pg_temp.u('d'), (select code from l3)), 'P0001', 'INVITE_CANCELED', '뺀 사람은 시작한 뒤에도 같아요');
select accept_invite(pg_temp.u('d'), (select code from l3), p_connect_only => true);
select ok(is_friend(pg_temp.u('a'), pg_temp.u('d')), '늦었어도 만든 사람과 연결만 할 수 있어요');

-- 자리, 다른 앱, 차단
create temp table r4 as select pg_temp.open('app.four', 'goal_days') as id;
create temp table l4 as select (challenge_link(pg_temp.u('a'), (select id from r4), false)).code;
select accept_invite(pg_temp.u('d'), (select code from l4), 'app.else', '다른 앱', 3);
select is(invite_preview((select code from l4)) ->> 'state', 'full', '둘이서만 할 수 있으면 한 명이 들어온 뒤 자리가 차요');
select throws_ok(format($$select accept_invite(%L, %L, 'app.four', '앱', 3)$$, pg_temp.u('e'), (select code from l4)), 'P0001', 'GROUP_FULL', '자리가 차면 들어올 수 없어요');
select friend_block(pg_temp.u('a'), pg_temp.u('d'));
select is(challenge_taken((select id from r4)), 1, '차단하면 모으는 도전에서도 빠져요');

-- 탈퇴
create temp table r5 as select pg_temp.open('app.five') as id;
select challenge_invite(pg_temp.u('a'), (select id from r5), pg_temp.u('b'), true);
select challenge_invite(pg_temp.u('a'), (select id from r5), pg_temp.u('c'), true);
select account_delete(pg_temp.u('b'));
select is(challenge_taken((select id from r5)), 2, '탈퇴한 사람은 모으는 도전에서 빠져요');
select account_delete(pg_temp.u('a'));
select is(pg_temp.st((select id from r5)), 'group void', '만든 사람이 탈퇴하면 모으던 도전은 없어져요');

select ok(not has_function_privilege('authenticated', 'challenge_invite(uuid, uuid, uuid, boolean)', 'execute'), '앱에서 직접 부를 수 없어요');
select ok(not has_function_privilege('authenticated', 'accept_invite(uuid, text, text, text, int, numeric, boolean)', 'execute'), '초대 수락도 앱에서 직접 부를 수 없어요');

select * from finish();
rollback;
