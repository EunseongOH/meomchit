create extension if not exists pgtap with schema extensions;
begin;
select plan(12);

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b'), ('00000000-0000-0000-0000-00000000000c');
insert into profiles (id, nickname) values
  ('00000000-0000-0000-0000-00000000000a', '민지'), ('00000000-0000-0000-0000-00000000000b', '서준'), ('00000000-0000-0000-0000-00000000000c', '하린');

create temp table t_code as select (create_invite('00000000-0000-0000-0000-00000000000a', 'friend', null, 1)).code;

select is(length((select code from t_code)), 8, '초대 코드는 8자예요');
select throws_ok(format('select accept_invite(%L, %L)', '00000000-0000-0000-0000-00000000000a', (select code from t_code)),
  'P0001', 'INVITE_SELF', '내 초대는 내가 수락할 수 없어요');
select lives_ok(format('select accept_invite(%L, %L)', '00000000-0000-0000-0000-00000000000b', lower((select code from t_code))),
  '친구 초대를 수락해요(소문자도 돼요)');
select ok(is_friend('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b'), '친구가 됐어요');
select throws_ok(format('select accept_invite(%L, %L)', '00000000-0000-0000-0000-00000000000c', (select code from t_code)),
  'P0001', 'INVITE_TAKEN', '한 번만 쓰는 초대는 두 번째 사람이 쓸 수 없어요');

update invites set expires_at = now() - interval '1 minute';
select throws_ok(format('select accept_invite(%L, %L)', '00000000-0000-0000-0000-00000000000c', (select code from t_code)),
  'P0001', 'INVITE_EXPIRED', '7일이 지나면 만료돼요');

select isnt(cheer_send('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b', '화이팅'), null, '친구에게 응원을 보내요');
select throws_ok($$ select cheer_send('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b', '또') $$,
  'P0001', 'CHEER_LIMIT', '같은 친구에게는 하루 한 번이에요');
select throws_ok($$ select cheer_send('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000c', '안녕') $$,
  'P0001', 'FRIEND_REQUIRED', '친구가 아니면 응원할 수 없어요');

insert into challenges (id, kind, creator, days, criterion, status) values
  ('20000000-0000-0000-0000-000000000001', 'duel', '00000000-0000-0000-0000-00000000000a', 3, 'fewer_opens', 'active');
insert into challenge_members (challenge_id, user_id, accept) values
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000a', 'accepted'),
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000b', 'accepted');
select friend_block('00000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000a');
select ok(not is_friend('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b'), '차단하면 친구가 끊겨요');
select is((select status from challenges where id = '20000000-0000-0000-0000-000000000001'), 'void', '둘 사이 1:1 도전은 무효예요');

create temp table t_code2 as select (create_invite('00000000-0000-0000-0000-00000000000a', 'friend')).code;
select throws_ok(format('select accept_invite(%L, %L)', '00000000-0000-0000-0000-00000000000b', (select code from t_code2)),
  'P0001', 'INVITE_BLOCKED', '차단한 사이에는 초대를 받을 수 없어요');

select * from finish();
rollback;
