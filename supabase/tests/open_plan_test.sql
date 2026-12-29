create extension if not exists pgtap with schema extensions;
begin;
select plan(16);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
create function pg_temp.can_group(e jsonb) returns boolean language sql as $$ select (e -> 'features' -> 'group_challenge.create' ->> 'enabled')::boolean $$;
insert into auth.users (id) values (pg_temp.u('a')), (pg_temp.u('b')), (pg_temp.u('c'));
insert into profiles (id, nickname) values (pg_temp.u('a'), '하나곰'), (pg_temp.u('b'), '둘곰');

select is(pg_temp.can_group(entitlements_for(pg_temp.u('a'))), false, '시작하기 전에는 무료 한도예요');
select is((entitlements_for(pg_temp.u('a')) ->> 'open_free')::boolean, false, '아직 무료 공개로 쓰는 중이 아니에요');
select is(pg_temp.can_group(start_open_plan(pg_temp.u('a'), 'plus_yearly')), true, '시작하면 결제 없이 열려요');
select is((start_open_plan(pg_temp.u('a'), 'plus_monthly') ->> 'open_free')::boolean, true, '다시 눌러도 그대로 무료 공개예요');
select is((select plan from profiles where id = pg_temp.u('a')), 'plus', '표시용 사본도 맞춰요');
select is(pg_temp.can_group(entitlements_for(pg_temp.u('b'))), false, '누르지 않은 사람은 그대로예요');
select throws_ok($$ select start_open_plan(pg_temp.u('a'), 'nope') $$, 'P0001', 'OFFER_CLOSED', '없는 상품');
select throws_ok($$ select start_open_plan(pg_temp.u('c'), 'plus_yearly') $$, 'P0001', 'PROFILE_REQUIRED', '가입을 마쳐야 해요');

select is((apply_subscription(pg_temp.u('a'), 'tok', 'plus_yearly', 'active', now() + interval '1 year', false) ->> 'open_free')::boolean, false, '구독하면 구독으로 봐요');
update subscriptions set status = 'expired' where purchase_token = 'tok';
select is((entitlements_for(pg_temp.u('a')) ->> 'open_free')::boolean, true, '구독이 끝나도 무료 공개 중이면 계속 써요');

update plans set open_free = false where id = 'plus';
select is(pg_temp.can_group(entitlements_for(pg_temp.u('a'))), false, '무료 공개를 닫으면 무료 한도로 돌아가요');
select throws_ok($$ select start_open_plan(pg_temp.u('b'), 'plus_yearly') $$, 'P0001', 'OFFER_CLOSED', '닫은 뒤에는 시작할 수 없어요');

select is_empty($$ select p.product_id, l.lang from products p, unnest(array['ko', 'en', 'ja']) l(lang)
  except select product_id, lang from product_prices $$, '상품마다 세 언어의 가격이 있어요');

-- 이용 기록: 한 휴대폰은 1년을 골라 시작하고, 다른 휴대폰은 보기만 했어요
insert into analytics.events (id, install_id, name, at, app_version, lang, props) values
  (gen_random_uuid(), pg_temp.u('1'), 'screen_view', now() - interval '2 minutes', '1.0 (1)', 'ko', '{"screen": "Paywall"}'),
  (gen_random_uuid(), pg_temp.u('1'), 'purchase', now() - interval '1 minute', '1.0 (1)', 'ko', '{"step": "start", "product": "plus_yearly"}'),
  (gen_random_uuid(), pg_temp.u('1'), 'purchase', now(), '1.0 (1)', 'ko', '{"step": "open", "product": "plus_yearly"}'),
  (gen_random_uuid(), pg_temp.u('2'), 'screen_view', now(), '1.0 (1)', 'ja', '{"screen": "Paywall"}');
select results_eq($$ select sum(saw)::int, sum(started)::int, sum(started_year)::int, sum(started_month)::int, sum(opened_free)::int from analytics.stats_plus $$,
  $$ values (2, 1, 1, 0, 1) $$, '본 사람과 누른 사람, 고른 기간을 세요');
select results_eq($$ select install_id, picked, opened_free, lang from analytics.stats_plus_installs $$,
  $$ values (pg_temp.u('1'), 'P1Y', true, 'ko'), (pg_temp.u('2'), null, false, 'ja') $$, '휴대폰마다 무엇을 골랐는지 봐요');
select is(has_table_privilege('authenticated', 'analytics.stats_plus_installs', 'select'), false, '이용자는 볼 수 없어요');

select * from finish();
rollback;
