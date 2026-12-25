-- 같은 앱을 여러 도전에서 함께 줄일 수 있어요. 가족과도, 친구와도 유튜브를 같이 줄이는 경우예요.
-- 연 횟수는 휴대폰에서 한 번 세고, 도전마다 challenge_days에 같은 값으로 올라가요. 다른 도전에 있다는 사실은 서로에게 보이지 않아요.
-- 그래서 만들기와 참여에서 "이미 다른 도전에 걸린 앱" 확인만 빼요. 나머지는 이전과 같아요.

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

create or replace function public.challenge_open(
  p_user uuid, p_days int, p_criterion text, p_bet text, p_app text, p_app_label text, p_goal int, p_baseline numeric
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid := gen_random_uuid();
begin
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;
  if p_app is null then raise exception 'BAD_REQUEST'; end if;
  if p_criterion = 'goal_days' and p_goal is null then raise exception 'GOAL_REQUIRED'; end if;
  insert into challenges (id, kind, creator, days, criterion, bet, room, seats)
  values (v_id, 'group', p_user, p_days, p_criterion, nullif(trim(p_bet), ''), true, 2);
  insert into challenge_members (challenge_id, user_id, app_package, app_label, daily_goal, baseline_avg, accept, via, joined_at)
  values (v_id, p_user, p_app, p_app_label, p_goal, p_baseline, 'accepted', 'maker', now());
  return v_id;
end;
$$;

create or replace function public.challenge_join(
  p_user uuid, p_id uuid, p_app text, p_app_label text, p_goal int, p_baseline numeric, p_now timestamptz default now()
) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_creator_app text;
  v_accepted int;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.status <> 'sent' then raise exception 'CHALLENGE_EXPIRED'; end if;
  if c.created_at + interval '7 days' < p_now then raise exception 'CHALLENGE_EXPIRED'; end if;
  if p_app is null then raise exception 'BAD_REQUEST'; end if;

  select app_package into v_creator_app from challenge_members where challenge_id = p_id and user_id = c.creator;
  if v_creator_app is distinct from p_app and c.criterion <> 'goal_days' then
    -- 앱이 다르면 연 횟수를 그대로 비교할 수 없어요. 모으는 도전은 같은 앱만, 예전 1:1은 목표 지킨 날로 바꿔요.
    if c.room then raise exception 'APP_MUST_MATCH'; end if;
    if c.kind = 'duel' then
      if p_goal is null then raise exception 'GOAL_REQUIRED'; end if;
      update challenges set criterion = 'goal_days' where id = p_id;
      c.criterion := 'goal_days';
    end if;
  end if;
  if c.criterion = 'goal_days' and p_goal is null then raise exception 'GOAL_REQUIRED'; end if;

  update challenge_members set accept = 'accepted', app_package = p_app, app_label = p_app_label,
         daily_goal = p_goal, baseline_avg = p_baseline, joined_at = p_now
  where challenge_id = p_id and user_id = p_user and accept = 'pending';
  if not found then raise exception 'CHALLENGE_EXPIRED'; end if;

  insert into notify_queue (user_id, type, payload)
  values (c.creator, 'challenge_accepted', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user));

  if c.room then
    perform challenge_settle(p_id, p_now);
  elsif c.kind = 'duel' then
    perform challenge_schedule(p_id, p_now);
  else
    select count(*) into v_accepted from challenge_members where challenge_id = p_id and accept = 'accepted';
    if v_accepted >= 6 then perform challenge_schedule(p_id, p_now); end if;
  end if;
end;
$$;

drop function public.app_in_challenge(uuid, text, uuid);

-- 같은 두 사람이 여러 도전을 같이 해도 "멈칫이 꺼진 것 같아요"는 한 번만 알려요.
create or replace function public.detect_silent_devices(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('detect_silent_devices')) then return 0; end if;
  with silent as (
    select distinct m.challenge_id, m.user_id
    from challenge_members m
    join challenges c on c.id = m.challenge_id and c.status = 'active'
    where m.accept = 'accepted' and m.forfeited_at is null and is_device_silent(m.user_id, p_now)
  ), targets as (
    select distinct on (o.user_id, s.user_id) s.challenge_id, s.user_id as actor, o.user_id as target
    from silent s join challenge_members o on o.challenge_id = s.challenge_id and o.user_id <> s.user_id
      and o.accept = 'accepted' and o.forfeited_at is null
    where not exists (select 1 from notify_queue q where q.user_id = o.user_id and q.type = 'opponent_off'
                      and q.payload ->> 'actor_id' = s.user_id::text and q.created_at > p_now - interval '1 day')
    order by o.user_id, s.user_id, s.challenge_id
  )
  insert into notify_queue (user_id, type, payload, created_at)
  select target, 'opponent_off', jsonb_build_object('challenge_id', challenge_id, 'actor_id', actor), p_now from targets;
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

-- 제한 해제: 같은 앱을 줄이는 도전이 여럿이면 모든 도전에서 동의해야 풀려요.
-- 한 번 요청하면 도전마다 한 줄씩 만들고 ask_id로 묶어요. grant_until은 마지막 동의가 온 때에 한꺼번에 채워요.
alter table public.unlock_requests add column ask_id uuid not null default gen_random_uuid();
create index on public.unlock_requests (ask_id);

create or replace function public.unlock_request(
  p_user uuid, p_challenge uuid, p_app text, p_kind text, p_duration text, p_reason text, p_now timestamptz default now()
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_ask uuid := gen_random_uuid();
  v_targets uuid[];
  v_id uuid;
begin
  if not exists (select 1 from challenges where id = p_challenge and status = 'active') then raise exception 'CHALLENGE_EXPIRED'; end if;
  if not exists (select 1 from challenge_members where challenge_id = p_challenge and user_id = p_user
                 and accept = 'accepted' and forfeited_at is null) then raise exception 'BAD_REQUEST'; end if;
  select array_agg(c.id) into v_targets
  from challenge_members m join challenges c on c.id = m.challenge_id and c.status = 'active'
  where m.user_id = p_user and m.accept = 'accepted' and m.forfeited_at is null and (m.app_package = p_app or c.id = p_challenge);
  if exists (select 1 from unlock_requests where challenge_id = any(v_targets) and requester = p_user and status = 'pending') then
    raise exception 'REQUEST_PENDING';
  end if;
  -- 거절된 뒤 1시간은 다시 요청할 수 없어요.
  if exists (select 1 from unlock_requests where challenge_id = any(v_targets) and requester = p_user and status = 'denied'
             and created_at > p_now - interval '1 hour') then raise exception 'REQUEST_COOLDOWN'; end if;

  insert into unlock_requests (id, ask_id, challenge_id, requester, app_package, kind, duration, reason, expires_at, created_at)
  select gen_random_uuid(), v_ask, t, p_user, p_app, p_kind, p_duration, nullif(trim(p_reason), ''), p_now + interval '12 hours', p_now
  from unnest(v_targets) t;
  select id into v_id from unlock_requests where ask_id = v_ask and challenge_id = p_challenge;
  -- 두 도전에 모두 있는 사람에게는 한 번만 알려요.
  insert into notify_queue (user_id, type, payload)
  select distinct on (m.user_id) m.user_id, 'unlock_request',
         jsonb_build_object('challenge_id', r.challenge_id, 'request_id', r.id, 'actor_id', p_user)
  from unlock_requests r join challenge_members m on m.challenge_id = r.challenge_id
  where r.ask_id = v_ask and m.user_id <> p_user and m.accept = 'accepted' and m.forfeited_at is null
  order by m.user_id, (r.challenge_id = p_challenge) desc;
  return v_id;
end;
$$;

-- 투표. 두 도전에 모두 있는 사람은 한 번 답하면 두 곳에 같이 들어가요.
create or replace function public.unlock_vote(p_user uuid, p_request uuid, p_approve boolean, p_now timestamptz default now())
returns text
language plpgsql security definer set search_path = public as $$
declare
  r unlock_requests;
  s unlock_requests;
  v_others int;
  v_yes int;
  v_no int;
  v_need int;
  v_until timestamptz;
  v_denied boolean := false;
begin
  select * into r from unlock_requests where id = p_request;
  if not found then raise exception 'REQUEST_CLOSED'; end if;
  -- 두 도전에서 동시에 답해도 마지막 동의를 놓치지 않게 묶음 전체를 잠가요.
  perform 1 from unlock_requests where ask_id = r.ask_id order by id for update;
  select * into r from unlock_requests where id = p_request;
  if r.status <> 'pending' or r.expires_at <= p_now then raise exception 'REQUEST_CLOSED'; end if;
  if r.requester = p_user or not exists (select 1 from challenge_members where challenge_id = r.challenge_id
     and user_id = p_user and accept = 'accepted' and forfeited_at is null) then raise exception 'BAD_REQUEST'; end if;

  for s in select q.* from unlock_requests q join challenge_members m on m.challenge_id = q.challenge_id
           where q.ask_id = r.ask_id and q.status = 'pending' and m.user_id = p_user and m.accept = 'accepted' and m.forfeited_at is null loop
    insert into unlock_votes (request_id, voter, approve, at) values (s.id, p_user, p_approve, p_now)
    on conflict (request_id, voter) do update set approve = excluded.approve, at = excluded.at;
    select count(*) into v_others from challenge_members
    where challenge_id = s.challenge_id and user_id <> s.requester and accept = 'accepted' and forfeited_at is null;
    select count(*) filter (where approve), count(*) filter (where not approve) into v_yes, v_no
    from unlock_votes where request_id = s.id;
    v_need := votes_needed(v_others);
    if v_yes >= v_need then
      update unlock_requests set status = 'approved' where id = s.id;
    elsif v_others - v_no < v_need then
      update unlock_requests set status = 'denied' where id = s.id;
      v_denied := true;
    end if;
  end loop;

  if v_denied then
    -- 한 곳이라도 그대로 두기로 하면 풀리지 않아요. 나머지 요청도 닫아요.
    update unlock_requests set status = 'canceled' where ask_id = r.ask_id and status in ('pending', 'approved');
    insert into notify_queue (user_id, type, payload)
    values (r.requester, 'unlock_denied', jsonb_build_object('challenge_id', r.challenge_id, 'request_id', p_request));
  elsif not exists (
    select 1 from unlock_requests q
    join challenges c on c.id = q.challenge_id and c.status = 'active'
    join challenge_members m on m.challenge_id = c.id and m.user_id = q.requester and m.forfeited_at is null
    where q.ask_id = r.ask_id and q.status <> 'approved'
  ) then
    v_until := case r.duration
      when '1h' then p_now + interval '1 hour'
      when 'today' then next_day_start(r.requester, p_now)
      else (select min(c.ends_at) from unlock_requests q join challenges c on c.id = q.challenge_id
            where q.ask_id = r.ask_id and c.status = 'active') end;
    update unlock_requests set grant_until = v_until where ask_id = r.ask_id and status = 'approved';
    insert into notify_queue (user_id, type, payload)
    values (r.requester, 'unlock_approved', jsonb_build_object('challenge_id', r.challenge_id, 'request_id', p_request, 'until', v_until));
  end if;
  return (select status from unlock_requests where id = p_request);
end;
$$;

create or replace function public.unlock_cancel(p_user uuid, p_request uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_ask uuid;
begin
  select ask_id into v_ask from unlock_requests where id = p_request and requester = p_user;
  update unlock_requests set status = 'canceled'
  where ask_id = v_ask and (status = 'pending' or (status = 'approved' and grant_until is null))
    and exists (select 1 from unlock_requests q where q.ask_id = v_ask and q.status = 'pending');
  if not found then raise exception 'REQUEST_CLOSED'; end if;
end;
$$;

-- 1분마다: 12시간 지난 요청을 expired로. 묶음마다 한 번만 알려요.
create or replace function public.expire_unlock_requests(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('expire_unlock_requests')) then return 0; end if;
  with expired as (
    update unlock_requests set status = 'expired'
    where expires_at <= p_now and (status = 'pending' or (status = 'approved' and grant_until is null))
    returning id, ask_id, challenge_id, requester
  )
  insert into notify_queue (user_id, type, payload)
  select distinct on (ask_id) requester, 'unlock_expired', jsonb_build_object('challenge_id', challenge_id, 'request_id', id) from expired
  order by ask_id, id;
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

-- 새 도전이 시작되면 그 앱을 풀어 둔 것과 기다리던 요청은 끝나요. 새로 같이 줄이는 사람들은 동의한 적이 없으니까요.
create function public.end_unlocks_on_start() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  update unlock_requests q set
    status = case when q.status = 'pending' or q.grant_until is null then 'canceled' else q.status end,
    grant_until = least(q.grant_until, new.starts_at)
  from challenge_members m
  where m.challenge_id = new.id and m.accept = 'accepted' and q.requester = m.user_id and q.app_package = m.app_package
    and (q.status = 'pending' or (q.status = 'approved' and (q.grant_until is null or q.grant_until > new.starts_at)));
  return null;
end;
$$;
create trigger end_unlocks_on_start after update of status on public.challenges
  for each row when (new.status = 'active' and old.status <> 'active') execute function public.end_unlocks_on_start();
revoke all on function public.end_unlocks_on_start() from public, anon, authenticated;
