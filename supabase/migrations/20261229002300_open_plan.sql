-- 출시 기념 무료 공개. 결제를 받기 전에 가격을 보여 주고, 시작하기를 누르면 결제 없이 열어요.
-- 유료로 바꿀 때는 이용자에게 먼저 알린 뒤 plans.open_free를 false로 바꿔요. 그러면 무료로 쓰던 사람은 무료 한도로 돌아가요.
alter table public.plans add column open_free boolean not null default false;
update public.plans set open_free = true where id = 'plus';

-- 결제를 붙이기 전에 화면에 보여 줄 가격. 언어마다 하나씩이고, 결제를 붙이면 Play가 알려 준 가격을 써요.
create table public.product_prices (
  store text not null default 'google_play',
  product_id text not null,
  lang text not null check (lang in ('ko', 'en', 'ja')),
  price text not null,                          -- 화면에 그대로 보여 주는 글
  per_month text,                                -- 1년 상품을 한 달로 나눈 가격
  price_micros bigint not null check (price_micros > 0),  -- 할인율 계산용
  primary key (store, product_id, lang),
  foreign key (store, product_id) references public.products (store, product_id) on delete cascade
);
alter table public.product_prices enable row level security;
create policy product_prices_read on public.product_prices for select to anon, authenticated using (true);
grant select on public.product_prices to anon, authenticated;

insert into public.product_prices (product_id, lang, price, per_month, price_micros) values
  ('plus_monthly', 'ko', '2,900원', null, 2900000000),
  ('plus_yearly', 'ko', '15,000원', '1,250원', 15000000000),
  ('plus_monthly', 'en', '$1.99', null, 1990000),
  ('plus_yearly', 'en', '$9.99', '$0.83', 9990000),
  ('plus_monthly', 'ja', '¥300', null, 300000000),
  ('plus_yearly', 'ja', '¥1,500', '¥125', 1500000000);

-- 무료로 시작한 사람. 고른 기간은 계정과 잇지 않고 이용 기록에만 남겨요.
create table public.open_plans (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  plan_id text not null references public.plans (id),
  started_at timestamptz not null default now()
);
alter table public.open_plans enable row level security;

-- 지금 사용자의 요금제: 유효한 구독과 무료로 시작한 요금제 중 rank가 가장 높은 것. 같으면 구독이 먼저예요.
create or replace function public.current_plan(p_user uuid)
returns table (plan_id text, valid_until timestamptz)
language sql stable security definer set search_path = public as $$
  select coalesce(best.plan_id, 'free'), best.expires_at
  from (select 1) one
  left join lateral (
    select c.plan_id, c.expires_at
    from (
      select pr.plan_id, s.expires_at, true as paid
      from subscriptions s
      join products pr on pr.store = s.store and pr.product_id = s.product_id
      where s.user_id = p_user
        and s.status in ('active', 'grace', 'canceled')
        and (s.expires_at is null or s.expires_at > now())
      union all
      select o.plan_id, null, false from open_plans o where o.user_id = p_user
    ) c
    join plans pl on pl.id = c.plan_id
    where c.paid or pl.open_free
    order by pl.rank desc, c.paid desc, c.expires_at desc nulls first
    limit 1
  ) best on true;
$$;

-- 앱은 open_free로 구독이 아니라 무료로 쓰는 중인지 알아요.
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
  return v_result || jsonb_build_object(
    'valid_until', v_until + interval '3 days',
    'open_free', v_until is null and exists (
      select 1 from open_plans o join plans pl on pl.id = o.plan_id
      where o.user_id = p_user and o.plan_id = v_plan and pl.open_free));
end $$;

-- 결제 없이 시작하기. 무료 공개가 끝났으면 OFFER_CLOSED예요.
create function public.start_open_plan(p_user uuid, p_product text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  v_plan text;
begin
  select pr.plan_id into v_plan from products pr join plans pl on pl.id = pr.plan_id
  where pr.store = 'google_play' and pr.product_id = p_product and pr.active and pl.active and pl.open_free;
  if v_plan is null then raise exception 'OFFER_CLOSED'; end if;
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;
  insert into open_plans (user_id, plan_id) values (p_user, v_plan)
    on conflict (user_id) do update set plan_id = excluded.plan_id;
  update profiles set plan = (select c.plan_id from current_plan(p_user) c) where id = p_user;
  return entitlements_for(p_user);
end;
$$;
revoke all on function public.start_open_plan(uuid, text) from public, anon, authenticated;
grant execute on function public.start_open_plan(uuid, text) to service_role;

-- 이용 기록 보기 ----------------------------------------------------------------
-- 날마다: 안내를 본 휴대폰, 시작하기를 누른 휴대폰, 고른 기간, 결제 없이 열린 휴대폰
create or replace view analytics.stats_plus as
  select l.day,
    count(distinct install_id) filter (where name = 'screen_view' and props ->> 'screen' = 'Paywall') as saw,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'start') as started,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'done') as bought,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'canceled') as canceled,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'failed') as failed,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'start' and pr.period = 'P1Y') as started_year,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'start' and pr.period = 'P1M') as started_month,
    count(distinct install_id) filter (where name = 'purchase' and props ->> 'step' = 'open') as opened_free
  from analytics.live l
  left join public.products pr on pr.store = 'google_play' and pr.product_id = l.props ->> 'product'
  where l.name in ('screen_view', 'purchase') group by l.day order by l.day desc;

-- 휴대폰마다 한 줄: 멈칫 플러스 안내를 본 휴대폰이 무엇을 골랐고, 어떤 이용자이고, 그 뒤로 얼마나 더 썼는지
create view analytics.stats_plus_installs as
  with p as (
    select l.install_id,
      min(l.at) filter (where l.name = 'screen_view') as first_saw,
      count(*) filter (where l.name = 'screen_view') as times_saw,
      min(l.at) filter (where l.props ->> 'step' = 'start') as first_start,
      max(l.day) filter (where l.props ->> 'step' = 'start') as start_day,
      (array_agg(pr.period order by l.at desc) filter (where l.props ->> 'step' = 'start'))[1] as picked,
      coalesce(bool_or(l.props ->> 'step' = 'open'), false) as opened_free
    from analytics.live l
    left join public.products pr on pr.store = 'google_play' and pr.product_id = l.props ->> 'product'
    where l.name = 'purchase' or (l.name = 'screen_view' and l.props ->> 'screen' = 'Paywall')
    group by l.install_id
  )
  select p.install_id, p.first_saw, p.times_saw, p.first_start, p.picked, p.opened_free,
    i.lang, i.goals, i.rule, i.signed_in, i.day0, i.last_day, i.open_days, i.last_day - p.start_day as days_after_start
  from p join analytics.installs i using (install_id)
  order by p.first_start desc nulls last, p.first_saw desc;

revoke all on all tables in schema analytics from public, anon, authenticated;
