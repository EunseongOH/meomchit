-- 5단계 도전: 만들기, 수락, 시작, 취소, 기권, 하루 횟수, 판정, 예약 작업. 개발 스펙 7.1, 7.2, 9.2, 9.3, 기능 명세 8장.
-- 시각이 필요한 함수는 p_now를 받아서 테스트에서 시간을 앞당길 수 있어요(개발 스펙 11장).

alter table public.challenge_members add column if not exists baseline_avg numeric;   -- 도전 전 14일 하루 평균(가장 많이 줄인 사람 기준)
alter table public.challenge_members add column if not exists first_day date;          -- 이 참가자의 첫 날짜 키
alter table public.challenge_members add column if not exists score numeric;           -- 판정 값(기준마다 뜻이 달라요)

-- 사용자의 다음 하루 시작 시각
create or replace function public.next_day_start(p_user uuid, p_at timestamptz default now()) returns timestamptz
language sql stable security definer set search_path = public as $$
  select ((user_day_key(p_user, p_at) + 1)::timestamp + make_interval(mins => coalesce(p.day_start_min, 240)))
         at time zone coalesce(p.tz, 'Asia/Seoul')
  from profiles p where p.id = p_user;
$$;

-- 이 앱이 이미 끝나지 않은 다른 도전에 걸려 있는지
create or replace function public.app_in_challenge(p_user uuid, p_app text, p_except uuid default null) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from challenge_members m join challenges c on c.id = m.challenge_id
    where m.user_id = p_user and m.app_package = p_app and m.accept <> 'declined' and m.forfeited_at is null
      and c.status in ('sent', 'waiting', 'active') and c.id is distinct from p_except);
$$;

create or replace function public.challenge_create(
  p_user uuid, p_kind text, p_members uuid[], p_days int, p_criterion text, p_bet text,
  p_app text, p_app_label text, p_goal int, p_baseline numeric
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid := gen_random_uuid();
  v_member uuid;
  v_link boolean := coalesce(array_length(p_members, 1), 0) = 0;
begin
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;
  if p_kind = 'duel' and not v_link and array_length(p_members, 1) <> 1 then raise exception 'BAD_REQUEST'; end if;
  if p_kind = 'group' and not v_link and array_length(p_members, 1) not between 2 and 5 then raise exception 'BAD_REQUEST'; end if;
  if p_criterion = 'goal_days' and p_goal is null then raise exception 'GOAL_REQUIRED'; end if;
  if p_app is null then raise exception 'BAD_REQUEST'; end if;
  if app_in_challenge(p_user, p_app) then raise exception 'APP_IN_OTHER_CHALLENGE'; end if;
  foreach v_member in array coalesce(p_members, '{}') loop
    if v_member = p_user or not is_friend(p_user, v_member) or is_blocked(p_user, v_member) then raise exception 'FRIEND_REQUIRED'; end if;
  end loop;

  insert into challenges (id, kind, creator, days, criterion, bet, via_link)
  values (v_id, p_kind, p_user, p_days, p_criterion, nullif(trim(p_bet), ''), v_link);
  insert into challenge_members (challenge_id, user_id, app_package, app_label, daily_goal, baseline_avg, accept)
  values (v_id, p_user, p_app, p_app_label, p_goal, p_baseline, 'accepted');
  foreach v_member in array coalesce(p_members, '{}') loop
    insert into challenge_members (challenge_id, user_id) values (v_id, v_member);
    insert into notify_queue (user_id, type, payload)
    values (v_member, 'challenge_received', jsonb_build_object('challenge_id', v_id, 'actor_id', p_user, 'days', p_days));
  end loop;
  return v_id;
end;
$$;

-- 모두 수락하면 시작 시각을 정해요: 참가자마다 다음 하루 시작을 구해 가장 늦은 것(9.2의 3번).
create or replace function public.challenge_schedule(p_id uuid, p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_start timestamptz;
  v_days int;
begin
  select max(next_day_start(m.user_id, p_now)) into v_start
  from challenge_members m where m.challenge_id = p_id and m.accept = 'accepted';
  select days into v_days from challenges where id = p_id;
  update challenges set status = 'waiting', starts_at = v_start, ends_at = v_start + make_interval(days => v_days)
  where id = p_id and status = 'sent';
  update challenge_members m set first_day = user_day_key(m.user_id, v_start),
         day_start_min = p.day_start_min, tz = p.tz
  from profiles p where p.id = m.user_id and m.challenge_id = p_id and m.accept = 'accepted';
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'challenge_scheduled', jsonb_build_object('challenge_id', p_id, 'until', v_start)
  from challenge_members m where m.challenge_id = p_id and m.accept = 'accepted';
end;
$$;

-- 참가자 한 명의 수락 처리. 1:1에서 다른 앱을 고르면 기준이 목표 지킨 날로 바뀌어요(기능 명세 8장).
create or replace function public.challenge_join(
  p_user uuid, p_id uuid, p_app text, p_app_label text, p_goal int, p_baseline numeric, p_now timestamptz default now()
) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_creator_app text;
  v_accepted int;
  v_deadline timestamptz;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.status <> 'sent' then raise exception 'CHALLENGE_EXPIRED'; end if;
  -- 친구에게 보낸 도전은 48시간, 링크 도전은 7일 동안 받을 수 있어요.
  v_deadline := c.created_at + (case when c.via_link then interval '7 days' else interval '48 hours' end);
  if v_deadline < p_now then raise exception 'CHALLENGE_EXPIRED'; end if;
  if p_app is null then raise exception 'BAD_REQUEST'; end if;
  if app_in_challenge(p_user, p_app, p_id) then raise exception 'APP_IN_OTHER_CHALLENGE'; end if;

  if c.kind = 'duel' then
    select app_package into v_creator_app from challenge_members where challenge_id = p_id and user_id = c.creator;
    if v_creator_app <> p_app and c.criterion <> 'goal_days' then
      if p_goal is null then raise exception 'GOAL_REQUIRED'; end if;
      update challenges set criterion = 'goal_days' where id = p_id;
      c.criterion := 'goal_days';
    end if;
  end if;
  if c.criterion = 'goal_days' and p_goal is null then raise exception 'GOAL_REQUIRED'; end if;

  update challenge_members set accept = 'accepted', app_package = p_app, app_label = p_app_label,
         daily_goal = p_goal, baseline_avg = p_baseline
  where challenge_id = p_id and user_id = p_user and accept = 'pending';
  if not found then raise exception 'CHALLENGE_EXPIRED'; end if;

  insert into notify_queue (user_id, type, payload)
  values (c.creator, 'challenge_accepted', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user));

  if c.kind = 'duel' then
    perform challenge_schedule(p_id, p_now);
  else
    select count(*) into v_accepted from challenge_members where challenge_id = p_id and accept = 'accepted';
    if v_accepted >= 6 then perform challenge_schedule(p_id, p_now); end if;
  end if;
end;
$$;

create or replace function public.challenge_respond(
  p_user uuid, p_id uuid, p_accept boolean, p_app text, p_app_label text, p_goal int, p_baseline numeric,
  p_now timestamptz default now()
) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
begin
  if not in_challenge(p_id, p_user) then raise exception 'CHALLENGE_EXPIRED'; end if;
  if p_accept then
    perform challenge_join(p_user, p_id, p_app, p_app_label, p_goal, p_baseline, p_now);
    return;
  end if;
  select * into c from challenges where id = p_id for update;
  if c.status <> 'sent' then raise exception 'CHALLENGE_EXPIRED'; end if;
  update challenge_members set accept = 'declined' where challenge_id = p_id and user_id = p_user and accept = 'pending';
  if c.kind = 'duel' then
    update challenges set status = 'canceled' where id = p_id and status = 'sent';
  end if;
  insert into notify_queue (user_id, type, payload)
  values (c.creator, 'challenge_declined', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user));
end;
$$;

-- 여럿이 도전을 만든 사람이 먼저 시작(수락 3명 이상, 만든 사람 포함)
create or replace function public.challenge_start(p_user uuid, p_id uuid, p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_accepted int;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.creator <> p_user or c.kind <> 'group' then raise exception 'BAD_REQUEST'; end if;
  if c.status <> 'sent' then raise exception 'ALREADY_STARTED'; end if;
  select count(*) into v_accepted from challenge_members where challenge_id = p_id and accept = 'accepted';
  if v_accepted < 3 then raise exception 'NOT_ENOUGH_MEMBERS'; end if;
  -- 아직 답하지 않은 사람은 빠져요.
  delete from challenge_members where challenge_id = p_id and accept = 'pending';
  perform challenge_schedule(p_id, p_now);
end;
$$;

create or replace function public.challenge_cancel(p_user uuid, p_id uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.creator <> p_user then raise exception 'BAD_REQUEST'; end if;
  if c.status not in ('sent', 'waiting') then raise exception 'ALREADY_STARTED'; end if;
  update challenges set status = 'canceled' where id = p_id;
  update invites set canceled_at = now() where challenge_id = p_id and canceled_at is null;
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'challenge_canceled', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user)
  from challenge_members m where m.challenge_id = p_id and m.user_id <> p_user and m.accept <> 'declined';
end;
$$;

-- 판정(기능 명세 8장). 같은 값이면 같은 순위, 기권한 사람은 맨 뒤.
--  fewer_opens: 연 횟수 합이 적을수록 위. 기록이 없는 날은 그 사람이 올린 날의 평균으로 채워요.
--  goal_days: 하루 목표 이하인 날 수가 많을수록 위. 기록이 없는 날과 3시간 넘게 꺼진 날은 지킨 날에서 빼요.
--  most_reduced: (도전 전 평균 - 도전 중 평균) / 도전 전 평균이 클수록 위. 도전 전 평균이 0이면 0이에요.
create or replace function public.challenge_judge(p_id uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.status <> 'active' then return; end if;

  with stats as (
    select m.user_id, m.forfeited_at, m.daily_goal, m.baseline_avg,
           count(d.day_key) as reported, coalesce(sum(d.opens), 0) as total,
           count(*) filter (where d.opens <= m.daily_goal and d.gap_minutes <= 180) as kept
    from challenge_members m
    left join challenge_days d on d.challenge_id = m.challenge_id and d.user_id = m.user_id
      and d.day_key between m.first_day and m.first_day + (c.days - 1)
    where m.challenge_id = p_id and m.accept = 'accepted'
    group by m.user_id, m.forfeited_at, m.daily_goal, m.baseline_avg
  ), scored as (
    select user_id, forfeited_at,
      case c.criterion
        when 'fewer_opens' then case when reported = 0 then null else total::numeric / reported * c.days end
        when 'goal_days' then kept::numeric
        else case when coalesce(baseline_avg, 0) = 0 or reported = 0 then 0
                  else (baseline_avg - total::numeric / reported) / baseline_avg end
      end as score
    from stats
  ), ranked as (
    select user_id, score,
      case when forfeited_at is not null or score is null then null
           else dense_rank() over (partition by (forfeited_at is null and score is not null)
                                   order by case when c.criterion = 'fewer_opens' then round(score, 4) else -round(score, 4) end)
      end as rnk
    from scored
  )
  update challenge_members m set score = r.score,
         rank = coalesce(r.rnk, (select coalesce(max(rnk), 0) + 1 from ranked))
  from ranked r where m.challenge_id = p_id and m.user_id = r.user_id;

  update challenges set status = 'finished', result_ready_at = now() where id = p_id;
  update unlock_requests set status = 'canceled' where challenge_id = p_id and status = 'pending';
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'challenge_result', jsonb_build_object('challenge_id', p_id, 'days', c.days)
  from challenge_members m where m.challenge_id = p_id and m.accept = 'accepted';
end;
$$;

-- 기권. 1:1이면 상대 승리로 바로 끝나요. 여럿이면 남은 사람이 한 명일 때 끝나요.
create or replace function public.challenge_forfeit(p_user uuid, p_id uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_left int;
begin
  select * into c from challenges where id = p_id for update;
  if not found or not in_challenge(p_id, p_user) then raise exception 'BAD_REQUEST'; end if;
  if c.status <> 'active' then raise exception 'CHALLENGE_EXPIRED'; end if;
  update challenge_members set forfeited_at = now() where challenge_id = p_id and user_id = p_user and forfeited_at is null;
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'member_forfeited', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user)
  from challenge_members m where m.challenge_id = p_id and m.user_id <> p_user and m.accept = 'accepted';
  select count(*) into v_left from challenge_members
  where challenge_id = p_id and accept = 'accepted' and forfeited_at is null;
  if v_left <= 1 then perform challenge_judge(p_id); end if;
end;
$$;

-- 하루 연 횟수 올리기(같은 날은 마지막 값으로 덮어써요). 기록 기기 확인은 함수에서 해요.
create or replace function public.day_count(
  p_user uuid, p_id uuid, p_day date, p_opens int, p_gap int, p_device uuid
) returns void
language plpgsql security definer set search_path = public as $$
declare
  m challenge_members;
  c challenges;
begin
  if (select record_device_id from profiles where id = p_user) is distinct from p_device then
    raise exception 'NOT_RECORD_DEVICE';
  end if;
  select * into c from challenges where id = p_id;
  select * into m from challenge_members where challenge_id = p_id and user_id = p_user and accept = 'accepted';
  if c.id is null or m.user_id is null or c.status <> 'active' or m.first_day is null
     or p_day < m.first_day or p_day > m.first_day + (c.days - 1) then
    raise exception 'DAY_OUT_OF_RANGE';
  end if;
  insert into challenge_days (challenge_id, user_id, day_key, opens, gap_minutes, updated_at)
  values (p_id, p_user, p_day, greatest(p_opens, 0), greatest(coalesce(p_gap, 0), 0), now())
  on conflict (challenge_id, user_id, day_key) do update
    set opens = excluded.opens, gap_minutes = excluded.gap_minutes, updated_at = now();
end;
$$;

-- 예약 작업(7.2). 상태 변경은 이전 상태 조건으로 해서 두 번 처리되지 않아요.
create or replace function public.start_challenges(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('start_challenges')) then return 0; end if;
  with started as (
    update challenges set status = 'active' where status = 'waiting' and starts_at <= p_now returning id
  )
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'challenge_started', jsonb_build_object('challenge_id', s.id)
  from started s join challenge_members m on m.challenge_id = s.id and m.accept = 'accepted';
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

create or replace function public.finish_challenges(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid;
  v_n int := 0;
begin
  if not pg_try_advisory_xact_lock(hashtext('finish_challenges')) then return 0; end if;
  -- 마지막 날이 끝나고 6시간 지나면 판정해요(늦게 온 확정값을 기다리는 시간).
  for v_id in select id from challenges where status = 'active' and ends_at + interval '6 hours' <= p_now loop
    perform challenge_judge(v_id);
    v_n := v_n + 1;
  end loop;
  return v_n;
end;
$$;

create or replace function public.expire_challenge_invites(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('expire_challenge_invites')) then return 0; end if;
  with expired as (
    update challenges set status = 'canceled'
    where status = 'sent' and created_at + case when via_link then interval '7 days' else interval '48 hours' end <= p_now
    returning id, creator
  )
  insert into notify_queue (user_id, type, payload)
  select creator, 'challenge_expired', jsonb_build_object('challenge_id', id) from expired;
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

-- 초대 수락에 도전 참가를 더해요(9.3의 4번). 친구 맺기와 도전 수락이 한 트랜잭션이에요.
drop function if exists public.accept_invite(uuid, text);
create or replace function public.accept_invite(
  p_user uuid, p_code text, p_app text default null, p_app_label text default null,
  p_goal int default null, p_baseline numeric default null
) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  inv invites;
  inviter_ok boolean;
begin
  select * into inv from invites where code = upper(p_code) for update;
  if not found or inv.expires_at < now() then raise exception 'INVITE_EXPIRED'; end if;
  if inv.canceled_at is not null then raise exception 'INVITE_CANCELED'; end if;
  if inv.inviter = p_user then raise exception 'INVITE_SELF'; end if;
  select deleted_at is null into inviter_ok from profiles where id = inv.inviter;
  if not coalesce(inviter_ok, false) then raise exception 'INVITE_CANCELED'; end if;
  if is_blocked(inv.inviter, p_user) then raise exception 'INVITE_BLOCKED'; end if;
  if inv.max_uses is not null and inv.used >= inv.max_uses then raise exception 'INVITE_TAKEN'; end if;
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;

  insert into friendships (user_a, user_b) values (least(inv.inviter, p_user), greatest(inv.inviter, p_user))
  on conflict do nothing;
  if found then
    insert into notify_queue (user_id, type, payload)
    values (inv.inviter, 'friend_joined', jsonb_build_object('actor_id', p_user));
  end if;

  if inv.kind = 'challenge' then
    if (select count(*) from challenge_members where challenge_id = inv.challenge_id) >= 6 then raise exception 'GROUP_FULL'; end if;
    insert into challenge_members (challenge_id, user_id) values (inv.challenge_id, p_user) on conflict do nothing;
    perform challenge_join(p_user, inv.challenge_id, p_app, p_app_label, p_goal, p_baseline);
  end if;

  update invites set used = used + 1 where code = inv.code;
  return jsonb_build_object('kind', inv.kind, 'inviter', inv.inviter, 'challenge_id', inv.challenge_id);
end;
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'next_day_start(uuid, timestamptz)', 'app_in_challenge(uuid, text, uuid)',
    'challenge_create(uuid, text, uuid[], int, text, text, text, text, int, numeric)',
    'challenge_schedule(uuid, timestamptz)',
    'challenge_join(uuid, uuid, text, text, int, numeric, timestamptz)',
    'challenge_respond(uuid, uuid, boolean, text, text, int, numeric, timestamptz)',
    'challenge_start(uuid, uuid, timestamptz)', 'challenge_cancel(uuid, uuid)', 'challenge_judge(uuid)',
    'challenge_forfeit(uuid, uuid)', 'day_count(uuid, uuid, date, int, int, uuid)',
    'start_challenges(timestamptz)', 'finish_challenges(timestamptz)', 'expire_challenge_invites(timestamptz)',
    'accept_invite(uuid, text, text, text, int, numeric)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;

-- pg_cron이 있으면 예약해요(호스팅 Supabase는 대시보드에서 pg_cron을 켜야 해요).
do $$
begin
  if exists (select 1 from pg_available_extensions where name = 'pg_cron') then
    create extension if not exists pg_cron;
    perform cron.schedule('start_challenges', '*/5 * * * *', 'select public.start_challenges()');
    perform cron.schedule('finish_challenges', '*/15 * * * *', 'select public.finish_challenges()');
    perform cron.schedule('expire_challenge_invites', '*/5 * * * *', 'select public.expire_challenge_invites()');
    perform cron.schedule('cleanup_deleted_accounts', '0 18 * * *', 'select public.cleanup_deleted_accounts()');
  end if;
end;
$$;
