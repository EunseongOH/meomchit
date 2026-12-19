-- 7단계 결제: 구독 반영, 체험 끝 알림. 개발 스펙 7.1, 7.2, 8.4.
alter table public.subscriptions add column if not exists in_trial boolean not null default false;
create index if not exists subscriptions_user on public.subscriptions (user_id);

-- 서버가 Play에서 확인한 구독 상태를 저장하고, 화면 표시용 사본(profiles.plan, plus_until)을 맞춰요.
-- 권한 판단은 늘 entitlements_for()로 해요.
create or replace function public.apply_subscription(
  p_user uuid, p_token text, p_product text, p_status text, p_expires timestamptz, p_in_trial boolean
) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  v_owner uuid;
  v_plan text;
  v_until timestamptz;
begin
  if not exists (select 1 from products where store = 'google_play' and product_id = p_product) then
    raise exception 'PURCHASE_INVALID';
  end if;
  select user_id into v_owner from subscriptions where purchase_token = p_token;
  -- 다른 계정이 이미 쓴 구매는 받지 않아요(한 구매는 한 계정에).
  if v_owner is not null and p_user is not null and v_owner <> p_user then raise exception 'PURCHASE_INVALID'; end if;
  v_owner := coalesce(v_owner, p_user);
  if v_owner is null then raise exception 'PURCHASE_INVALID'; end if;

  insert into subscriptions (user_id, store, product_id, purchase_token, status, expires_at, in_trial, updated_at)
  values (v_owner, 'google_play', p_product, p_token, p_status, p_expires, coalesce(p_in_trial, false), now())
  on conflict (purchase_token) do update
    set product_id = excluded.product_id, status = excluded.status, expires_at = excluded.expires_at,
        in_trial = excluded.in_trial, updated_at = now();

  select plan_id, valid_until into v_plan, v_until from current_plan(v_owner);
  update profiles set plan = v_plan, plus_until = v_until where id = v_owner;
  return entitlements_for(v_owner);
end;
$$;

-- 매일 09:00(서울): 내일 체험이 끝나는 사용자에게 알림
create or replace function public.trial_ending(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('trial_ending')) then return 0; end if;
  insert into notify_queue (user_id, type, payload)
  select s.user_id, 'trial_ending', jsonb_build_object('until', s.expires_at)
  from subscriptions s
  where s.in_trial and s.status = 'active'
    and s.expires_at > p_now + interval '12 hours' and s.expires_at <= p_now + interval '36 hours'
    and not exists (select 1 from notify_queue q where q.user_id = s.user_id and q.type = 'trial_ending'
                    and q.created_at > p_now - interval '2 days');
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

revoke all on function public.apply_subscription(uuid, text, text, text, timestamptz, boolean) from public, anon, authenticated;
revoke all on function public.trial_ending(timestamptz) from public, anon, authenticated;
grant execute on function public.apply_subscription(uuid, text, text, text, timestamptz, boolean) to service_role;
grant execute on function public.trial_ending(timestamptz) to service_role;

do $$
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    perform cron.schedule('trial_ending', '0 0 * * *', 'select public.trial_ending()');
  end if;
end;
$$;
