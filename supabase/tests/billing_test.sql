create extension if not exists pgtap with schema extensions;
begin;
select plan(5);

insert into auth.users (id) values ('00000000-0000-0000-0000-00000000000a'), ('00000000-0000-0000-0000-00000000000b');
insert into profiles (id, nickname) values ('00000000-0000-0000-0000-00000000000a', '민지'), ('00000000-0000-0000-0000-00000000000b', '서준');

select is((apply_subscription('00000000-0000-0000-0000-00000000000a', 'tok1', 'plus_yearly', 'active', now() + interval '30 hours', true)
  -> 'features' -> 'group_challenge.create' ->> 'enabled')::boolean, true, '구독하면 플러스 권한이 켜져요');
select is((select plan from profiles where id = '00000000-0000-0000-0000-00000000000a'), 'plus', '표시용 사본도 플러스예요');
select throws_ok($$ select apply_subscription('00000000-0000-0000-0000-00000000000b', 'tok1', 'plus_yearly', 'active', now() + interval '1 day', false) $$,
  'P0001', 'PURCHASE_INVALID', '다른 계정의 구매는 받지 않아요');
select is(trial_ending(), 1, '내일 체험이 끝나면 알려요');
select is((apply_subscription(null, 'tok1', 'plus_yearly', 'expired', now() - interval '1 minute', false)
  -> 'features' -> 'group_challenge.create' ->> 'enabled')::boolean, false, '알림으로 만료가 오면 무료로 돌아가요');

select * from finish();
rollback;
