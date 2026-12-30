-- 도전의 하루 시작 시간을 만들 때 골라요. 고르지 않으면(예전 앱) 만든 사람의 설정을 써요. 시간대는 만든 사람의 것이에요.
create or replace function public.set_challenge_day_start() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.day_start_min is null or new.tz is null then
    select coalesce(new.day_start_min, p.day_start_min), coalesce(new.tz, p.tz) into new.day_start_min, new.tz
    from profiles p where p.id = new.creator;
  end if;
  return new;
end;
$$;

drop function public.challenge_open(uuid, int, text, text, text, text, int, numeric);
create function public.challenge_open(
  p_user uuid, p_days int, p_criterion text, p_bet text, p_app text, p_app_label text, p_goal int, p_baseline numeric,
  p_day_start int default null
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid := gen_random_uuid();
begin
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;
  if p_app is null then raise exception 'BAD_REQUEST'; end if;
  if p_criterion = 'goal_days' and p_goal is null then raise exception 'GOAL_REQUIRED'; end if;
  insert into challenges (id, kind, creator, days, criterion, bet, room, seats, day_start_min)
  values (v_id, 'group', p_user, p_days, p_criterion, nullif(trim(p_bet), ''), true, 2, p_day_start);
  insert into challenge_members (challenge_id, user_id, app_package, app_label, daily_goal, baseline_avg, accept, via, joined_at)
  values (v_id, p_user, p_app, p_app_label, p_goal, p_baseline, 'accepted', 'maker', now());
  return v_id;
end;
$$;
revoke all on function public.challenge_open(uuid, int, text, text, text, text, int, numeric, int) from public, anon, authenticated;
grant execute on function public.challenge_open(uuid, int, text, text, text, text, int, numeric, int) to service_role;
