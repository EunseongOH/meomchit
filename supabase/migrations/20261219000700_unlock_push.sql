-- 5단계 허락 요청과 푸시 보내기. 개발 스펙 7.1, 7.2, 8.3, 9.4, 기능 명세 5장.

-- 허락에 필요한 수: 나를 뺀 참가자의 절반보다 많은 수(1:1은 1명, 4명이면 2명)
create or replace function public.votes_needed(p_others int) returns int
language sql immutable as $$ select p_others / 2 + 1 $$;

create or replace function public.unlock_request(
  p_user uuid, p_challenge uuid, p_app text, p_kind text, p_duration text, p_reason text, p_now timestamptz default now()
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid := gen_random_uuid();
  v_last timestamptz;
begin
  if not exists (select 1 from challenges where id = p_challenge and status = 'active') then raise exception 'CHALLENGE_EXPIRED'; end if;
  if not exists (select 1 from challenge_members where challenge_id = p_challenge and user_id = p_user
                 and accept = 'accepted' and forfeited_at is null) then raise exception 'BAD_REQUEST'; end if;
  if exists (select 1 from unlock_requests where challenge_id = p_challenge and requester = p_user and status = 'pending') then
    raise exception 'REQUEST_PENDING';
  end if;
  -- 거절된 뒤 1시간은 다시 요청할 수 없어요.
  select max(created_at) into v_last from unlock_requests
  where challenge_id = p_challenge and requester = p_user and status = 'denied';
  if v_last is not null and v_last > p_now - interval '1 hour' then raise exception 'REQUEST_COOLDOWN'; end if;

  insert into unlock_requests (id, challenge_id, requester, app_package, kind, duration, reason, expires_at, created_at)
  values (v_id, p_challenge, p_user, p_app, p_kind, p_duration, nullif(trim(p_reason), ''), p_now + interval '12 hours', p_now);
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'unlock_request', jsonb_build_object('challenge_id', p_challenge, 'request_id', v_id, 'actor_id', p_user)
  from challenge_members m
  where m.challenge_id = p_challenge and m.user_id <> p_user and m.accept = 'accepted' and m.forfeited_at is null;
  return v_id;
end;
$$;

-- 투표. 과반 허락이면 approved, 과반 허락이 더는 안 되면 denied(9.4의 4번).
create or replace function public.unlock_vote(p_user uuid, p_request uuid, p_approve boolean, p_now timestamptz default now())
returns text
language plpgsql security definer set search_path = public as $$
declare
  r unlock_requests;
  v_others int;
  v_yes int;
  v_no int;
  v_need int;
  v_until timestamptz;
begin
  select * into r from unlock_requests where id = p_request for update;
  if not found or r.status <> 'pending' or r.expires_at <= p_now then raise exception 'REQUEST_CLOSED'; end if;
  if r.requester = p_user or not exists (select 1 from challenge_members where challenge_id = r.challenge_id
     and user_id = p_user and accept = 'accepted' and forfeited_at is null) then raise exception 'BAD_REQUEST'; end if;

  insert into unlock_votes (request_id, voter, approve, at) values (p_request, p_user, p_approve, p_now)
  on conflict (request_id, voter) do update set approve = excluded.approve, at = excluded.at;

  select count(*) into v_others from challenge_members
  where challenge_id = r.challenge_id and user_id <> r.requester and accept = 'accepted' and forfeited_at is null;
  select count(*) filter (where approve), count(*) filter (where not approve) into v_yes, v_no
  from unlock_votes where request_id = p_request;
  v_need := votes_needed(v_others);

  if v_yes >= v_need then
    v_until := case r.duration
      when '1h' then p_now + interval '1 hour'
      when 'today' then next_day_start(r.requester, p_now)
      else (select ends_at from challenges where id = r.challenge_id) end;
    update unlock_requests set status = 'approved', grant_until = v_until where id = p_request;
    insert into notify_queue (user_id, type, payload)
    values (r.requester, 'unlock_approved', jsonb_build_object('challenge_id', r.challenge_id, 'request_id', p_request, 'until', v_until));
    return 'approved';
  elsif v_others - v_no < v_need then
    update unlock_requests set status = 'denied' where id = p_request;
    insert into notify_queue (user_id, type, payload)
    values (r.requester, 'unlock_denied', jsonb_build_object('challenge_id', r.challenge_id, 'request_id', p_request));
    return 'denied';
  end if;
  return 'pending';
end;
$$;

create or replace function public.unlock_cancel(p_user uuid, p_request uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  update unlock_requests set status = 'canceled' where id = p_request and requester = p_user and status = 'pending';
  if not found then raise exception 'REQUEST_CLOSED'; end if;
end;
$$;

-- 1분마다: 12시간 지난 요청을 expired로
create or replace function public.expire_unlock_requests(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  v_n int;
begin
  if not pg_try_advisory_xact_lock(hashtext('expire_unlock_requests')) then return 0; end if;
  with expired as (
    update unlock_requests set status = 'expired' where status = 'pending' and expires_at <= p_now
    returning id, challenge_id, requester
  )
  insert into notify_queue (user_id, type, payload)
  select requester, 'unlock_expired', jsonb_build_object('challenge_id', challenge_id, 'request_id', id) from expired;
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

-- 15분마다: 도전 중인데 기록 기기가 2시간 넘게 조용하거나 접근성이 꺼졌으면 상대에게 알려요(하루 1번).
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
    join profiles p on p.id = m.user_id
    left join devices d on d.id = p.record_device_id
    where m.accept = 'accepted' and m.forfeited_at is null
      and (d.id is null or d.last_seen_at < p_now - interval '2 hours' or d.accessibility_on = false)
  ), targets as (
    select s.challenge_id, s.user_id as actor, o.user_id as target
    from silent s join challenge_members o on o.challenge_id = s.challenge_id and o.user_id <> s.user_id
      and o.accept = 'accepted' and o.forfeited_at is null
    where not exists (select 1 from notify_queue q where q.user_id = o.user_id and q.type = 'opponent_off'
                      and q.payload ->> 'actor_id' = s.user_id::text and q.created_at > p_now - interval '1 day')
  )
  insert into notify_queue (user_id, type, payload, created_at)
  select target, 'opponent_off', jsonb_build_object('challenge_id', challenge_id, 'actor_id', actor), p_now from targets;
  get diagnostics v_n = row_count;
  return v_n;
end;
$$;

-- 푸시 보내기 준비(8.3). 밤 10시부터 아침 8시(받는 사람 시간대)에는 급한 알림만 보내고 나머지는 아침 8시로 미뤄요.
-- 꺼낸 줄은 sent_at을 채워 두고, 보내기에 실패하면 notify_requeue로 되돌려요.
create or replace function public.notify_claim(p_limit int default 100, p_now timestamptz default now())
returns table (id bigint, user_id uuid, type text, payload jsonb, tokens text[], actor_nickname text)
language plpgsql security definer set search_path = public as $$
begin
  update notify_queue q set send_after =
      ((((p_now at time zone p.tz)::date + case when extract(hour from p_now at time zone p.tz) >= 22 then 1 else 0 end)
        + time '08:00')::timestamp at time zone p.tz)
  from profiles p
  where p.id = q.user_id and q.sent_at is null and q.send_after <= p_now
    and q.type not in ('unlock_request', 'unlock_approved', 'unlock_denied', 'challenge_result', 'other_device_login')
    and (extract(hour from p_now at time zone p.tz) >= 22 or extract(hour from p_now at time zone p.tz) < 8);

  return query
  with picked as (
    select q.id from notify_queue q
    where q.sent_at is null and q.send_after <= p_now
    order by q.id limit p_limit for update skip locked
  ), marked as (
    update notify_queue q set sent_at = p_now from picked where q.id = picked.id
    returning q.id, q.user_id, q.type, q.payload
  )
  select m.id, m.user_id, m.type, m.payload,
         array(select d.fcm_token from devices d where d.user_id = m.user_id and d.fcm_token is not null),
         (select pr.nickname from profiles pr where pr.id = (m.payload ->> 'actor_id')::uuid)
  from marked m;
end;
$$;

create or replace function public.notify_requeue(p_ids bigint[]) returns void
language sql security definer set search_path = public as $$
  update notify_queue set sent_at = null, send_after = now() + interval '5 minutes' where id = any(p_ids);
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'unlock_request(uuid, uuid, text, text, text, text, timestamptz)', 'unlock_vote(uuid, uuid, boolean, timestamptz)',
    'unlock_cancel(uuid, uuid)', 'expire_unlock_requests(timestamptz)', 'detect_silent_devices(timestamptz)',
    'notify_claim(int, timestamptz)', 'notify_requeue(bigint[])'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;

do $$
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    perform cron.schedule('expire_unlock_requests', '* * * * *', 'select public.expire_unlock_requests()');
    perform cron.schedule('detect_silent_devices', '*/15 * * * *', 'select public.detect_silent_devices()');
  end if;
end;
$$;
