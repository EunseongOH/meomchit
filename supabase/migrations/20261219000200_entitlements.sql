-- 요금제와 기능 권한. 개발 스펙 8.7 기준.
-- 요금제 이름이나 유료 기능이 바뀌면 이 테이블의 값만 바꿔요. 앱과 함수 코드는 기능 키로만 물어봐요.

create table public.features (
  key text primary key,
  kind text not null check (kind in ('flag', 'limit')),
  overflow text not null default 'none'        -- choose, disable_oldest, lock_old, block_new, none
);

create table public.plans (
  id text primary key,                          -- free, plus, plus_2027 ...
  name_key text not null,                       -- 앱 문자열 리소스 키
  rank int not null,
  active boolean not null default true
);

create table public.plan_features (
  plan_id text not null references public.plans (id) on delete cascade,
  feature_key text not null references public.features (key) on delete cascade,
  enabled boolean not null default true,
  limit_value int,                              -- null = 한도 없음
  primary key (plan_id, feature_key)
);

create table public.products (
  store text not null,
  product_id text not null,
  plan_id text not null references public.plans (id),
  period text not null,                         -- P1M, P1Y
  trial_days int not null default 0,
  active boolean not null default true,
  primary key (store, product_id)
);

create table public.user_overrides (
  user_id uuid not null references public.profiles (id) on delete cascade,
  feature_key text not null references public.features (key) on delete cascade,
  enabled boolean,
  limit_value int,                              -- null = 그대로, -1 = 한도 없음
  reason text,
  until timestamptz,
  primary key (user_id, feature_key)
);

create table public.config_meta (
  id int primary key default 1 check (id = 1),
  version int not null default 1
);
insert into public.config_meta (id, version) values (1, 1);

-- 설정이 바뀌면 버전을 올려서 앱이 새로 받아가게 해요.
create or replace function public.bump_config_version() returns trigger
language plpgsql as $$
begin
  update public.config_meta set version = version + 1 where id = 1;
  return null;
end $$;

create trigger features_bump after insert or update or delete on public.features
  for each statement execute function public.bump_config_version();
create trigger plan_features_bump after insert or update or delete on public.plan_features
  for each statement execute function public.bump_config_version();
create trigger plans_bump after insert or update or delete on public.plans
  for each statement execute function public.bump_config_version();

-- 처음 값. 개발 스펙 8.7의 표와 같아요.
insert into public.features (key, kind, overflow) values
  ('restricted_apps.max', 'limit', 'choose'),
  ('sentences.max', 'limit', 'disable_oldest'),
  ('history.days', 'limit', 'lock_old'),
  ('group_challenge.create', 'flag', 'none'),
  ('challenge.concurrent.max', 'limit', 'block_new'),
  ('sentence_packs.premium', 'flag', 'disable_oldest'),
  ('time_windows.max', 'limit', 'disable_oldest');

insert into public.plans (id, name_key, rank) values
  ('free', 'plan_free', 0),
  ('plus', 'plan_plus', 10);

insert into public.plan_features (plan_id, feature_key, enabled, limit_value) values
  ('free', 'restricted_apps.max', true, 3),
  ('free', 'sentences.max', true, 5),
  ('free', 'history.days', true, 28),
  ('free', 'group_challenge.create', false, null),
  ('free', 'challenge.concurrent.max', true, 3),
  ('free', 'sentence_packs.premium', false, null),
  ('free', 'time_windows.max', true, null),
  ('plus', 'restricted_apps.max', true, null),
  ('plus', 'sentences.max', true, null),
  ('plus', 'history.days', true, null),
  ('plus', 'group_challenge.create', true, null),
  ('plus', 'challenge.concurrent.max', true, 3),
  ('plus', 'sentence_packs.premium', true, null),
  ('plus', 'time_windows.max', true, null);

insert into public.products (store, product_id, plan_id, period, trial_days) values
  ('google_play', 'plus_monthly', 'plus', 'P1M', 0),
  ('google_play', 'plus_yearly', 'plus', 'P1Y', 7);

-- 요금제 하나의 기본 권한. 로그인 전에도 부를 수 있어요.
create or replace function public.plan_defaults(p_plan text)
returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'plan', p_plan,
    'config_version', (select version from config_meta where id = 1),
    'valid_until', null,
    'features', coalesce(jsonb_object_agg(f.key, jsonb_build_object(
        'enabled', coalesce(pf.enabled, true),
        'limit', pf.limit_value,
        'overflow', f.overflow)), '{}'::jsonb))
  from features f
  left join plan_features pf on pf.feature_key = f.key and pf.plan_id = p_plan;
$$;

-- 지금 사용자의 요금제: 유효한 구독 중 rank가 가장 높은 것, 없으면 free.
create or replace function public.current_plan(p_user uuid)
returns table (plan_id text, valid_until timestamptz)
language sql stable security definer set search_path = public as $$
  select coalesce(best.plan_id, 'free'), best.expires_at
  from (select 1) one
  left join lateral (
    select pr.plan_id, s.expires_at
    from subscriptions s
    join products pr on pr.store = s.store and pr.product_id = s.product_id
    join plans pl on pl.id = pr.plan_id
    where s.user_id = p_user
      and s.status in ('active', 'grace', 'canceled')
      and (s.expires_at is null or s.expires_at > now())
    order by pl.rank desc, s.expires_at desc nulls first
    limit 1
  ) best on true;
$$;

-- 앱과 Edge Function이 쓰는 권한 계산. 요금제 기본값 위에 user_overrides를 덮어요.
create or replace function public.entitlements_for(p_user uuid)
returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare
  v_plan text;
  v_until timestamptz;
  v_result jsonb;
  r record;
begin
  select plan_id, valid_until into v_plan, v_until from current_plan(p_user);
  v_result := plan_defaults(v_plan);
  for r in
    select o.feature_key, o.enabled, o.limit_value
    from user_overrides o
    where o.user_id = p_user and (o.until is null or o.until > now())
  loop
    v_result := jsonb_set(v_result, array['features', r.feature_key],
      (v_result -> 'features' -> r.feature_key)
        || jsonb_strip_nulls(jsonb_build_object('enabled', r.enabled))
        || case when r.limit_value is null then '{}'::jsonb
                -- -1은 한도 없음으로 바꾸는 값이에요.
                when r.limit_value < 0 then jsonb_build_object('limit', null)
                else jsonb_build_object('limit', r.limit_value) end);
  end loop;
  return jsonb_set(v_result, '{valid_until}',
    coalesce(to_jsonb(v_until + interval '3 days'), 'null'::jsonb));
end $$;

create or replace function public.my_entitlements()
returns jsonb
language sql stable security definer set search_path = public as $$
  select entitlements_for(auth.uid());
$$;

revoke all on function public.entitlements_for(uuid) from public, anon, authenticated;
grant execute on function public.plan_defaults(text) to anon, authenticated;
grant execute on function public.my_entitlements() to authenticated;
