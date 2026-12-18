create extension if not exists pgtap with schema extensions;
begin;
select plan(4);

select is(
  (plan_defaults('free') -> 'features' -> 'restricted_apps.max' ->> 'limit')::int, 3,
  '무료 제한 앱 한도는 설정값을 따라요');

select ok(
  (plan_defaults('plus') -> 'features' -> 'restricted_apps.max' -> 'limit') = 'null'::jsonb,
  '플러스는 제한 앱 한도가 없어요');

select is(
  (plan_defaults('free') -> 'features' -> 'group_challenge.create' ->> 'enabled')::boolean, false,
  '무료는 여럿이 도전을 만들 수 없어요');

update plan_features set limit_value = 4 where plan_id = 'free' and feature_key = 'restricted_apps.max';
select is(
  (plan_defaults('free') -> 'features' -> 'restricted_apps.max' ->> 'limit')::int, 4,
  '한도를 바꾸면 코드 수정 없이 반영돼요');

select * from finish();
rollback;
