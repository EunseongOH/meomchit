create extension if not exists pgtap with schema extensions;
begin;
select plan(9);

insert into auth.users (id) values
  ('00000000-0000-0000-0000-00000000000a'),
  ('00000000-0000-0000-0000-00000000000b'),
  ('00000000-0000-0000-0000-00000000000c');
insert into profiles (id, nickname) values
  ('00000000-0000-0000-0000-00000000000a', '민지'),
  ('00000000-0000-0000-0000-00000000000b', '서준'),
  ('00000000-0000-0000-0000-00000000000c', '하린');

select is(register_device('00000000-0000-0000-0000-00000000000a', '10000000-0000-0000-0000-000000000001', 't1', 'android', '1.0'),
  null::uuid, '첫 기기는 이전 기록 기기가 없어요');
select is(register_device('00000000-0000-0000-0000-00000000000a', '10000000-0000-0000-0000-000000000002', 't2', 'android', '1.0'),
  '10000000-0000-0000-0000-000000000001'::uuid, '다른 기기로 로그인하면 이전 기록 기기를 돌려줘요');
select is((select count(*)::int from notify_queue where user_id = '00000000-0000-0000-0000-00000000000a' and type = 'other_device_login'),
  1, '이전 기기에 보낼 푸시가 큐에 들어가요');
select throws_ok($$ select register_device('00000000-0000-0000-0000-0000000000ff', '10000000-0000-0000-0000-000000000003', null, null, null) $$,
  'P0001', 'PROFILE_REQUIRED', '프로필이 없으면 기기를 등록하지 않아요');

insert into friendships (user_a, user_b) values ('00000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000b');
insert into challenges (id, kind, creator, days, criterion, status) values
  ('20000000-0000-0000-0000-000000000001', 'duel', '00000000-0000-0000-0000-00000000000a', 7, 'fewer_opens', 'active'),
  ('20000000-0000-0000-0000-000000000002', 'group', '00000000-0000-0000-0000-00000000000b', 7, 'fewer_opens', 'active');
insert into challenge_members (challenge_id, user_id, accept) values
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000a', 'accepted'),
  ('20000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-00000000000b', 'accepted'),
  ('20000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-00000000000a', 'accepted'),
  ('20000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-00000000000b', 'accepted'),
  ('20000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-00000000000c', 'accepted');

select account_delete('00000000-0000-0000-0000-00000000000a');

select ok((select deleted_at is not null and nickname is null from profiles where id = '00000000-0000-0000-0000-00000000000a'),
  '탈퇴하면 닉네임이 바로 사라져요');
select is((select status from challenges where id = '20000000-0000-0000-0000-000000000001'), 'void', '1:1 도전은 무효가 돼요');
select ok((select forfeited_at is not null from challenge_members
  where challenge_id = '20000000-0000-0000-0000-000000000002' and user_id = '00000000-0000-0000-0000-00000000000a'),
  '여럿이 도전은 기권으로 처리해요');
select is((select count(*)::int from friendships where user_a = '00000000-0000-0000-0000-00000000000a'), 0, '친구 관계를 지워요');
select is((select count(*)::int from notify_queue where type in ('challenge_void', 'member_left')), 3, '남은 참가자에게 푸시를 큐에 넣어요');

select * from finish();
rollback;
