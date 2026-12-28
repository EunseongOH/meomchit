-- 이용 기록(행동 이벤트). 계정과 잇지 않아요. 멈칫 화면 기록은 동의한 휴대폰에서만 와요. 이벤트 뜻은 docs/events.md.
-- API로 열리지 않는 analytics에 두어서 앱이나 다른 이용자는 읽을 수 없어요. 볼 때는 Supabase의 SQL 편집기에서 stats_ 뷰를 봐요.
create schema if not exists analytics;
revoke all on schema analytics from public;

create table analytics.events (
  id uuid primary key,
  install_id uuid not null,          -- 휴대폰에서 만든 임의의 값. 기록을 끄면 버리고, 다시 켜면 새로 만들어요
  session_id uuid,                   -- 멈칫 앱을 한 번 쓰는 동안(30분 쉬면 새로)
  name text not null,
  at timestamptz not null,           -- 휴대폰 시각
  received_at timestamptz not null default now(),
  app_version text,
  os smallint,
  lang text,
  signed_in boolean not null default false,
  plus boolean not null default false,
  props jsonb not null default '{}'
);
create index on analytics.events (name, at);
create index on analytics.events (install_id, at);
create index on analytics.events (at);
alter table analytics.events enable row level security;

-- 로그인 없이 부를 수 있는 함수라, 누가 가짜 기록을 쏟아부어도 DB가 가득 차지 않게 하루에 받는 수에 끝을 둬요.
create table analytics.intake (
  day date not null,
  install_id uuid not null,
  n int not null,
  primary key (day, install_id)
);
create table analytics.intake_total (day date primary key, n int not null);
alter table analytics.intake enable row level security;
alter table analytics.intake_total enable row level security;

create function public.events_ingest(p_install uuid, p_os int, p_signed_in boolean, p_plus boolean, p_events jsonb) returns int
language plpgsql security definer set search_path = '' as $$
declare
  v_day date := (now() at time zone 'utc')::date;
  v_n int := jsonb_array_length(p_events);
  v_mine int;
  v_all int;
  v_stored int;
begin
  insert into analytics.intake as i (day, install_id, n) values (v_day, p_install, v_n)
    on conflict (day, install_id) do update set n = i.n + excluded.n returning i.n into v_mine;
  insert into analytics.intake_total as t (day, n) values (v_day, v_n)
    on conflict (day) do update set n = t.n + excluded.n returning t.n into v_all;
  if v_mine > 5000 or v_all > 100000 then
    raise exception 'EVENTS_LIMIT';
  end if;
  insert into analytics.events (id, install_id, session_id, name, at, app_version, os, lang, signed_in, plus, props)
  select (e ->> 'id')::uuid, p_install, (e ->> 'session')::uuid, e ->> 'name', (e ->> 'at')::timestamptz,
         e ->> 'app', p_os, e ->> 'lang', p_signed_in, p_plus, e -> 'props'
  from jsonb_array_elements(p_events) e
  on conflict (id) do nothing;
  get diagnostics v_stored = row_count;
  return v_stored;
end;
$$;

-- 기록을 끄면 그동안 보낸 것을 지워요. p_pause_only면 멈칫 화면 기록만 지워요(app의 Event.pause와 같은 목록).
create function public.events_forget(p_install uuid, p_pause_only boolean) returns void
language sql security definer set search_path = '' as $$
  delete from analytics.events where install_id = p_install
    and (not p_pause_only or name in ('intervention_shown', 'intervention_step', 'intervention_result', 'time_up_result', 'limited_open'));
$$;

revoke all on function public.events_ingest(uuid, int, boolean, boolean, jsonb) from public, anon, authenticated;
revoke all on function public.events_forget(uuid, boolean) from public, anon, authenticated;
grant execute on function public.events_ingest(uuid, int, boolean, boolean, jsonb) to service_role;
grant execute on function public.events_forget(uuid, boolean) to service_role;

-- 1년이 지난 기록은 지워요(개인정보처리방침 4).
select cron.schedule('cleanup_events', '40 18 * * *', $job$
  delete from analytics.events where at < now() - interval '1 year';
  delete from analytics.intake where day < current_date - 7;
  delete from analytics.intake_total where day < current_date - 90;
$job$);

-- 자주 볼 숫자 ------------------------------------------------------------------
-- 날짜는 한국 시각이에요. 개발용 빌드(-debug)는 빼요.
create view analytics.live as
  select *, (at at time zone 'Asia/Seoul')::date as day
  from analytics.events
  where app_version is null or app_version not like '%-debug';

-- 날마다 쓴 휴대폰 수: 앱을 연 곳, 멈칫 화면을 본 곳, 접근성이 켜져 있던 곳
create view analytics.stats_daily as
  select day,
    count(distinct install_id) as installs,
    count(distinct install_id) filter (where name = 'app_open') as opened_app,
    count(distinct install_id) filter (where name = 'intervention_shown') as saw_pause,
    count(distinct install_id) filter (where name = 'daily_state' and (props ->> 'accessibility')::boolean) as protected
  from analytics.live group by day order by day desc;

-- 온보딩에서 어디까지 갔는지(처음 온 주별 휴대폰 수). 온보딩을 처음부터 본 휴대폰만 세요.
create view analytics.stats_onboarding as
  with s as (
    select install_id, min(day) filter (where props ->> 'screen' = 'Splash') as first_day,
      array_agg(distinct props ->> 'screen') as screens, bool_or(name = 'onboarding_done') as done
    from analytics.live where name in ('screen_view', 'onboarding_done') group by install_id
  )
  select date_trunc('week', first_day)::date as week, count(*) as splash,
    count(*) filter (where 'Intro' = any (screens)) as intro,
    count(*) filter (where 'Goal' = any (screens)) as goal,
    count(*) filter (where 'Permission' = any (screens)) as permission,
    count(*) filter (where 'PermissionMore' = any (screens)) as permission_on,
    count(*) filter (where 'AppSelect' = any (screens)) as app_select,
    count(*) filter (where 'RuleFirst' = any (screens)) as rule_first,
    count(*) filter (where 'MethodPick' = any (screens)) as method_pick,
    count(*) filter (where 'Preview' = any (screens)) as preview,
    count(*) filter (where done) as done
  from s where first_day is not null group by 1 order by 1 desc;

-- 멈칫 화면에서 무엇을 골랐는지. 나갔다가 돌아와 고르면 결과가 두 번 와서 시도마다 마지막 것만 봐요.
create view analytics.stats_pause as
  with last as (
    select distinct on (install_id, props ->> 'attempt') day, props ->> 'method' as method, props ->> 'outcome' as outcome,
      (props ->> 'seconds')::numeric as seconds
    from analytics.live where name = 'intervention_result'
    order by install_id, props ->> 'attempt', at desc
  )
  select day, method, count(*) as pauses,
    count(*) filter (where outcome = 'GAVE_UP') as gave_up,
    count(*) filter (where outcome = 'PASSED') as passed,
    count(*) filter (where outcome = 'EMERGENCY') as emergency,
    count(*) filter (where outcome = 'LEFT') as left_screen,
    round(100.0 * count(*) filter (where outcome in ('GAVE_UP', 'LEFT')) / count(*), 1) as not_opened_pct,
    percentile_cont(0.5) within group (order by seconds) as median_seconds
  from last group by day, method order by day desc, method;

-- 휴대폰마다 한 줄: 언제 왔고, 처음에 무엇을 골랐고, 마지막으로 언제 무엇을 했는지. 아래 코호트와 이탈 뷰가 이걸 써요.
create view analytics.installs as
  select install_id,
    min(day) as day0,
    max(day) as last_day,
    max(day) filter (where name = 'app_open') as last_open,
    max(day) filter (where name = 'daily_state' and (props ->> 'accessibility')::boolean) as last_protected,
    count(distinct day) filter (where name = 'app_open') as open_days,
    max(at) as last_at,
    (array_agg(app_version order by at))[1] as first_version,
    (array_agg(lang order by at desc))[1] as lang,
    bool_or(signed_in) as signed_in,
    bool_or(plus) as plus,
    bool_or(name = 'screen_view' and props ->> 'screen' = 'Splash') as saw_onboarding,
    bool_or(name = 'onboarding_done') as onboarded,
    (array_agg(props ->> 'goals' order by at) filter (where name = 'onboarding_done'))[1] as goals,
    (array_agg(props ->> 'rule' order by at) filter (where name = 'onboarding_done'))[1] as rule,
    (array_agg((props ->> 'invited')::boolean order by at) filter (where name = 'onboarding_done'))[1] as invited,
    (array_agg(props ->> 'screen' order by at desc) filter (where name = 'screen_view'))[1] as last_screen,
    (array_agg((props ->> 'accessibility')::boolean order by at desc) filter (where name = 'daily_state'))[1] as accessibility
  from analytics.live group by install_id;

-- 코호트: 처음 온 주(월요일)별로 몇 주 뒤까지 쓰는지. week_n = 0은 처음 온 날부터 7일이에요.
-- kept는 앱을 열었거나 접근성이 켜져 있던 휴대폰이에요. 멈칫은 앱을 안 열어도 쓰는 서비스라 opened만 보면 낮게 나와요.
-- 그 주에 온 모든 휴대폰이 week_n을 다 채웠을 때만 보여 줘요.
create view analytics.stats_cohort as
  with i as (select install_id, day0, date_trunc('week', day0)::date as cohort from analytics.installs),
  size as (select cohort, count(*) as installs from i group by cohort),
  used as (
    select i.cohort, (l.day - i.day0) / 7 as week_n, i.install_id,
      bool_or(l.name = 'app_open') as opened,
      bool_or(l.name = 'app_open' or (l.props ->> 'accessibility')::boolean) as kept
    from i join analytics.live l using (install_id)
    where l.name in ('app_open', 'daily_state') group by 1, 2, 3
  )
  select s.cohort, w.week_n, s.installs,
    count(u.install_id) filter (where u.kept) as kept,
    count(u.install_id) filter (where u.opened) as opened,
    round(100.0 * count(u.install_id) filter (where u.kept) / s.installs, 1) as kept_pct,
    round(100.0 * count(u.install_id) filter (where u.opened) / s.installs, 1) as opened_pct
  from size s
  cross join generate_series(0, 51) as w (week_n)
  left join used u on u.cohort = s.cohort and u.week_n = w.week_n
  where s.cohort + 6 + (w.week_n + 1) * 7 <= (now() at time zone 'Asia/Seoul')::date
  group by s.cohort, w.week_n, s.installs order by s.cohort desc, w.week_n;

-- 처음에 무엇을 고른 사람이 더 오래 쓰는지: 처음 고른 것별로 1일, 7일, 30일째 쓰는 비율(그날이 지난 휴대폰만 세요)
create view analytics.stats_retention as
  with t as (select (now() at time zone 'Asia/Seoul')::date as today),
  kept as (
    select distinct install_id, day from analytics.live
    where name = 'app_open' or (name = 'daily_state' and (props ->> 'accessibility')::boolean)
  ),
  traits as (
    select i.install_id, i.day0, v.trait, v.value from analytics.installs i cross join lateral (values
      ('all', 'all'), ('goals', i.goals), ('rule', i.rule), ('invited', i.invited::text), ('lang', i.lang),
      ('version', i.first_version), ('onboarded', i.onboarded::text), ('signed_in', i.signed_in::text)
    ) as v (trait, value) where v.value is not null
  )
  select trait, value, count(*) as installs,
    round(100.0 * count(*) filter (where k1.day is not null) / nullif(count(*) filter (where day0 + 1 < today), 0), 1) as day1_pct,
    round(100.0 * count(*) filter (where k7.day is not null) / nullif(count(*) filter (where day0 + 7 < today), 0), 1) as day7_pct,
    round(100.0 * count(*) filter (where k30.day is not null) / nullif(count(*) filter (where day0 + 30 < today), 0), 1) as day30_pct
  from traits cross join t
  left join kept k1 on k1.install_id = traits.install_id and k1.day = day0 + 1 and day0 + 1 < today
  left join kept k7 on k7.install_id = traits.install_id and k7.day = day0 + 7 and day0 + 7 < today
  left join kept k30 on k30.install_id = traits.install_id and k30.day = day0 + 30 and day0 + 30 < today
  group by trait, value order by trait, installs desc;

-- 이탈: 7일 넘게 아무 기록도 오지 않는 휴대폰과, 떠나기 직전 7일의 상황.
-- 멈칫은 앱을 안 열어도 하루에 한 번 daily_state를 보내요. 그것마저 끊겼으면 지웠거나 휴대폰이 멈칫을 멈춘 거예요.
-- 이유(situation)는 위에서부터 처음 맞는 것 하나이고, 짐작이에요. 직접 물어본 답이 아니에요.
create view analytics.stats_left_installs as
  with gone as (
    select * from analytics.installs where last_day < (now() at time zone 'Asia/Seoul')::date - 7
  ),
  recent as (
    select g.install_id,
      count(*) filter (where l.name = 'intervention_result' and l.props ->> 'outcome' = 'EMERGENCY') as emergencies,
      count(*) filter (where l.name = 'intervention_result' and l.props ->> 'outcome' = 'PASSED') as passed,
      count(*) filter (where l.name = 'intervention_result' and l.props ->> 'outcome' in ('GAVE_UP', 'LEFT')) as gave_up,
      count(*) filter (where l.name = 'snooze') as snoozes,
      count(*) filter (where l.name = 'app_remove') as removed_apps,
      count(*) filter (where l.name in ('server_action', 'login') and l.props ->> 'result' not in ('ok', 'canceled')) as errors,
      bool_or(l.name = 'permission_change' and l.props ->> 'kind' = 'accessibility' and not (l.props ->> 'on')::boolean) as turned_off
    from gone g join analytics.live l on l.install_id = g.install_id and l.at > g.last_at - interval '7 days'
    group by g.install_id
  )
  select g.install_id, g.day0, g.last_day, g.last_day - g.day0 as days_used, g.open_days, g.last_screen, g.first_version, g.lang, g.goals, g.rule, g.plus,
    r.emergencies, r.passed, r.gave_up, r.snoozes, r.removed_apps, r.errors,
    case
      when g.saw_onboarding and not g.onboarded then 'onboarding'          -- 온보딩을 마치지 못했어요(last_screen에서 멈췄어요)
      when g.accessibility is false and g.last_protected is null then 'never_on'  -- 접근성을 한 번도 켜지 않았어요
      when g.accessibility is false or r.turned_off then 'turned_off'      -- 접근성이 꺼진 채였어요
      when r.errors >= 3 then 'errors'                                     -- 서버 요청이 여러 번 실패했어요
      when g.last_screen = 'Paywall' then 'paywall'                        -- 마지막에 본 화면이 멈칫 플러스 안내예요
      when r.emergencies >= 3 then 'emergency'                             -- 급할 때 열기를 자주 썼어요(너무 막았을 수 있어요)
      when r.snoozes > 0 or r.removed_apps > 0 then 'loosened'             -- 잠시 쉬거나 앱을 뺐어요
      when r.passed >= 5 and r.passed >= 4 * r.gave_up then 'no_effect'    -- 멈칫 화면을 봐도 거의 다 열었어요
      else 'quiet'                                                         -- 눈에 띄는 일이 없었어요
    end as situation
  from gone g join recent r using (install_id);

create view analytics.stats_left as
  select date_trunc('week', last_day)::date as left_week, situation, count(*) as installs,
    round(avg(days_used), 1) as avg_days_used, mode() within group (order by last_screen) as last_screen
  from analytics.stats_left_installs group by 1, 2 order by 1 desc, 3 desc;

-- 화면마다 앱을 닫은 비율: 한 번 쓰는 동안(session) 마지막으로 본 화면이에요.
create view analytics.stats_exit as
  with v as (
    select props ->> 'screen' as screen, session_id,
      row_number() over (partition by session_id order by at desc, id) as from_last
    from analytics.live where name = 'screen_view' and session_id is not null
  )
  select screen, count(distinct session_id) as sessions, count(*) filter (where from_last = 1) as exits,
    round(100.0 * count(*) filter (where from_last = 1) / count(distinct session_id), 1) as exit_pct
  from v group by screen order by exits desc;

-- 같이 줄이기: 초대, 도전, 응원 같은 서버 요청이 얼마나 되고 얼마나 실패하는지
create view analytics.stats_actions as
  select day, props ->> 'action' as action, count(*) as tries, count(distinct install_id) as installs,
    count(*) filter (where props ->> 'result' = 'ok') as ok
  from analytics.live where name = 'server_action' group by 1, 2 order by 1 desc, 3 desc;

-- 멈칫 플러스: 안내 화면을 본 곳부터 구독까지
create view analytics.stats_plus as
  select day,
    count(distinct install_id) filter (where name = 'screen_view' and props ->> 'screen' = 'Paywall') as saw,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'start') as started,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'done') as bought,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'canceled') as canceled,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'failed') as failed
  from analytics.live where name in ('screen_view', 'purchase') group by day order by day desc;

revoke all on all tables in schema analytics from public, anon, authenticated;
