create extension if not exists pgtap with schema extensions;
begin;
select plan(25);

create function pg_temp.today() returns date language sql as $$ select (now() at time zone 'Asia/Seoul')::date $$;
-- 오늘(한국)에서 며칠 전 낮 12시
create function pg_temp.ago(p_days int, p_sec int default 0) returns text language sql as $$
  select (((pg_temp.today() - p_days) + time '12:00') at time zone 'Asia/Seoul' + make_interval(secs => p_sec))::text;
$$;
create sequence pg_temp.n;
create function pg_temp.ev(p_name text, p_at text, p_props jsonb default '{}', p_session text default null) returns jsonb language sql as $$
  select jsonb_build_object('id', ('00000000-0000-4000-8000-' || lpad(nextval('pg_temp.n')::text, 12, '0')), 'name', p_name, 'at', p_at,
    'app', '1.0 (1)', 'lang', 'ko', 'session', p_session, 'props', p_props);
$$;
create function pg_temp.phone(p_n int) returns uuid language sql as $$ select ('10000000-0000-4000-8000-' || lpad(p_n::text, 12, '0'))::uuid $$;
create function pg_temp.send(p_install int, variadic p_events jsonb[]) returns int language sql as $$
  select events_ingest(pg_temp.phone(p_install), 34, false, false, to_jsonb(p_events));
$$;

-- 1: 20일 전에 와서 온보딩을 마치고 지금까지 쓰는 휴대폰
select is(pg_temp.send(1,
  pg_temp.ev('app_open', pg_temp.ago(20)),
  pg_temp.ev('screen_view', pg_temp.ago(20, 1), '{"screen": "Splash"}', '20000000-0000-4000-8000-000000000001'),
  pg_temp.ev('screen_view', pg_temp.ago(20, 2), '{"screen": "Intro"}', '20000000-0000-4000-8000-000000000001'),
  pg_temp.ev('onboarding_done', pg_temp.ago(20, 3), '{"goals": "sleep", "rule": "EVERY", "invited": false}'),
  pg_temp.ev('daily_state', pg_temp.ago(19), '{"accessibility": true}'),
  pg_temp.ev('intervention_shown', pg_temp.ago(19), '{"attempt": "a", "method": "TYPING"}'),
  pg_temp.ev('intervention_result', pg_temp.ago(19, 5), '{"attempt": "a", "method": "TYPING", "outcome": "LEFT", "seconds": 5}'),
  pg_temp.ev('intervention_result', pg_temp.ago(19, 20), '{"attempt": "a", "method": "TYPING", "outcome": "GAVE_UP", "seconds": 20}'),
  pg_temp.ev('daily_state', pg_temp.ago(1), '{"accessibility": true}')
), 9, '보낸 만큼 저장해요');
select is(events_ingest(pg_temp.phone(1), 34, false, false, jsonb_build_array(
  jsonb_build_object('id', '00000000-0000-4000-8000-000000000001', 'name', 'app_open', 'at', now(), 'props', '{}'::jsonb))), 0, '같은 이벤트를 다시 보내도 한 번만 저장해요');
-- 2: 권한 화면에서 멈춘 휴대폰
select pg_temp.send(2, pg_temp.ev('app_open', pg_temp.ago(20)),
  pg_temp.ev('screen_view', pg_temp.ago(20, 1), '{"screen": "Splash"}', '20000000-0000-4000-8000-000000000002'),
  pg_temp.ev('screen_view', pg_temp.ago(20, 2), '{"screen": "Permission"}', '20000000-0000-4000-8000-000000000002'));
-- 3: 급할 때 열기를 자주 쓰고 사라진 휴대폰
select pg_temp.send(3, pg_temp.ev('app_open', pg_temp.ago(20)), pg_temp.ev('daily_state', pg_temp.ago(12), '{"accessibility": true}'),
  pg_temp.ev('intervention_result', pg_temp.ago(12, 1), '{"attempt": "a", "outcome": "EMERGENCY"}'),
  pg_temp.ev('intervention_result', pg_temp.ago(12, 2), '{"attempt": "b", "outcome": "EMERGENCY"}'),
  pg_temp.ev('intervention_result', pg_temp.ago(12, 3), '{"attempt": "c", "outcome": "EMERGENCY"}'));
-- 4: 접근성이 꺼진 뒤 사라진 휴대폰
select pg_temp.send(4, pg_temp.ev('app_open', pg_temp.ago(20)), pg_temp.ev('daily_state', pg_temp.ago(15), '{"accessibility": true}'),
  pg_temp.ev('daily_state', pg_temp.ago(14), '{"accessibility": false}'));
-- 5: 개발용 빌드
select pg_temp.send(5, pg_temp.ev('app_open', pg_temp.ago(20)));
update analytics.events set app_version = '1.0 (1)-debug' where install_id = pg_temp.phone(5);

select results_eq($$ select sum(splash)::int, sum(intro)::int, sum(permission)::int, sum(done)::int from analytics.stats_onboarding $$, $$ values (2, 1, 1, 1) $$, '온보딩을 어디까지 갔는지 세요');
select results_eq($$ select pauses::int, gave_up::int, left_screen::int from analytics.stats_pause where method = 'TYPING' $$, $$ values (1, 1, 0) $$, '시도마다 마지막 결과만 세요');
select is((select opened_app::int from analytics.stats_daily where day = pg_temp.today() - 20), 4, '개발용 빌드는 빼고 날마다 세요');
select results_eq($$ select install_id, situation, last_screen from analytics.stats_left_installs order by install_id $$,
  $$ values (pg_temp.phone(2), 'onboarding', 'Permission'), (pg_temp.phone(3), 'emergency', null), (pg_temp.phone(4), 'turned_off', null) $$, '떠난 휴대폰의 상황을 짐작해요. 쓰는 휴대폰은 없어요');
select is((select sum(installs)::int from analytics.stats_left), 3, '이탈을 주별로 모아요');
select results_eq($$ select sum(installs)::int, sum(kept)::int, sum(opened)::int from analytics.stats_cohort where week_n = 0 $$, $$ values (4, 4, 4) $$, '첫 주 코호트');
select results_eq($$ select sum(kept)::int, sum(opened)::int from analytics.stats_cohort where week_n = 1 $$, $$ values (1, 0) $$, '앱을 안 열어도 접근성이 켜져 있으면 쓰는 거예요');
select is((select count(*)::int from analytics.stats_cohort where week_n = 3), 0, '아직 다 지나지 않은 주는 보여 주지 않아요');
select results_eq($$ select installs::int, day1_pct, day7_pct, day30_pct from analytics.stats_retention where trait = 'all' $$, $$ values (4, 25.0, 0.0, null::numeric) $$, '아직 안 된 30일은 비워 둬요');
select results_eq($$ select value, day1_pct from analytics.stats_retention where trait = 'goals' $$, $$ values ('sleep', 100.0) $$, '처음 고른 것별로 봐요');
select results_eq($$ select screen, sessions::int, exits::int from analytics.stats_exit order by screen $$,
  $$ values ('Intro', 1, 1), ('Permission', 1, 1), ('Splash', 2, 0) $$, '어느 화면에서 앱을 닫았는지 세요');

select events_forget(pg_temp.phone(1), true);
select is((select count(*)::int from analytics.events where install_id = pg_temp.phone(1)), 6, '멈칫 화면 기록만 지울 수 있어요');
select events_forget(pg_temp.phone(1), false);
select is((select count(*)::int from analytics.events where install_id = pg_temp.phone(1)), 0, '모두 끄면 다 지워요');
select ok((select count(*) > 0 from analytics.events), '다른 휴대폰의 기록은 그대로예요');

update analytics.intake set n = 4999 where install_id = pg_temp.phone(2);
select throws_ok($$ select pg_temp.send(2, pg_temp.ev('app_open', pg_temp.ago(1)), pg_temp.ev('app_open', pg_temp.ago(1))) $$,
  'EVENTS_LIMIT', '한 휴대폰이 하루에 너무 많이 보내면 받지 않아요');
update analytics.intake_total set n = 100000;
select throws_ok($$ select pg_temp.send(6, pg_temp.ev('app_open', pg_temp.ago(1))) $$, 'EVENTS_LIMIT', '모두 합쳐서도 끝이 있어요');

select is(has_schema_privilege('anon', 'analytics', 'usage'), false, '로그인 전에는 볼 수 없어요');
select is(has_schema_privilege('authenticated', 'analytics', 'usage'), false, '이용자는 볼 수 없어요');
select is(has_table_privilege('authenticated', 'analytics.events', 'select'), false, '표도 볼 수 없어요');
select is(has_function_privilege('anon', 'public.events_ingest(uuid, int, boolean, boolean, jsonb)', 'execute'), false, '저장은 서버 함수만 해요');
select is(has_function_privilege('authenticated', 'public.events_ingest(uuid, int, boolean, boolean, jsonb)', 'execute'), false, '로그인해도 직접 저장할 수 없어요');
select is(has_function_privilege('anon', 'public.events_forget(uuid, boolean)', 'execute'), false, '지우기도 서버 함수만 해요');
select is(has_function_privilege('authenticated', 'public.events_forget(uuid, boolean)', 'execute'), false, '남의 기록을 지울 수 없어요');

select * from finish();
rollback;
