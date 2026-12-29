-- 같이하는 도전은 모두 같은 시각에 하루가 바뀌어요. 개발 스펙 9.2.
-- 전에는 참가자마다 자기 하루 시작 시간으로 세어서, 같은 날짜여도 횟수를 센 시간대가 서로 달랐어요.
-- 만든 사람의 하루 시작 시간과 시간대를 도전을 만들 때 정해 두고, 나중에 설정을 바꿔도 그 도전은 그대로예요.

-- null이면 이 규칙이 생기기 전에 시작 시각이 정해진 도전이에요. 끝날 때까지 참가자마다 세던 방식 그대로예요.
alter table public.challenges add column day_start_min int check (day_start_min between 0 and 1439);
alter table public.challenges add column tz text;

create function public.day_key_at(p_at timestamptz, p_tz text, p_start_min int) returns date
language sql stable set search_path = public as $$
  select ((p_at at time zone p_tz) - make_interval(mins => p_start_min))::date;
$$;

create function public.day_start_at(p_day date, p_tz text, p_start_min int) returns timestamptz
language sql stable set search_path = public as $$
  select (p_day::timestamp + make_interval(mins => p_start_min)) at time zone p_tz;
$$;

create function public.set_challenge_day_start() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.day_start_min is null or new.tz is null then
    select p.day_start_min, p.tz into new.day_start_min, new.tz from profiles p where p.id = new.creator;
  end if;
  return new;
end;
$$;
create trigger challenges_day_start before insert on public.challenges
  for each row execute function public.set_challenge_day_start();

-- 아직 사람을 모으는 도전은 시작 시각이 정해지지 않아서 새 규칙으로 맞춰요.
update public.challenges c set day_start_min = p.day_start_min, tz = p.tz
from public.profiles p where p.id = c.creator and c.status = 'sent';

-- 시작 시각을 정해요. 모으던 도전은 답하지 않은 사람을 빼고, 둘이면 1:1, 셋부터 여럿이 도전이 돼요.
-- 시작, 끝, 첫 날짜는 모두 도전의 하루 시작 시간으로 정해요.
create or replace function public.challenge_schedule(p_id uuid, p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_start timestamptz;
  v_first date;
begin
  if (select room and status = 'sent' from challenges where id = p_id) then
    delete from notify_queue q using challenge_members m
    where m.challenge_id = p_id and m.accept = 'pending' and q.user_id = m.user_id and q.sent_at is null
      and q.type = 'challenge_received' and q.payload ->> 'challenge_id' = p_id::text;
    delete from challenge_members where challenge_id = p_id and accept = 'pending';
    update challenges set kind = case when challenge_taken(p_id) = 2 then 'duel' else 'group' end where id = p_id;
  end if;
  select * into c from challenges where id = p_id;
  v_first := day_key_at(p_now, c.tz, c.day_start_min) + 1;
  v_start := day_start_at(v_first, c.tz, c.day_start_min);
  update challenges set status = 'waiting', starts_at = v_start, ends_at = day_start_at(v_first + c.days, c.tz, c.day_start_min)
  where id = p_id and status = 'sent';
  update challenge_members m set first_day = v_first, day_start_min = c.day_start_min, tz = c.tz
  where m.challenge_id = p_id and m.accept = 'accepted';
  insert into notify_queue (user_id, type, payload)
  select m.user_id, 'challenge_scheduled', jsonb_build_object('challenge_id', p_id, 'until', v_start)
  from challenge_members m where m.challenge_id = p_id and m.accept = 'accepted';
end;
$$;

-- '오늘 하루'는 도전의 하루가 끝날 때까지예요.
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
      -- 하루가 먼저 끝나는 도전까지만 풀어요. 더 길면 그 도전의 다음 날까지 풀려요.
      when 'today' then (select min(case when c.day_start_min is null then next_day_start(r.requester, p_now)
              else day_start_at(day_key_at(p_now, c.tz, c.day_start_min) + 1, c.tz, c.day_start_min) end)
            from unlock_requests q join challenges c on c.id = q.challenge_id
            where q.ask_id = r.ask_id and c.status = 'active')
      else (select min(c.ends_at) from unlock_requests q join challenges c on c.id = q.challenge_id
            where q.ask_id = r.ask_id and c.status = 'active') end;
    update unlock_requests set grant_until = v_until where ask_id = r.ask_id and status = 'approved';
    insert into notify_queue (user_id, type, payload)
    values (r.requester, 'unlock_approved', jsonb_build_object('challenge_id', r.challenge_id, 'request_id', p_request, 'until', v_until));
  end if;
  return (select status from unlock_requests where id = p_request);
end;
$$;

-- 참여하기 전에 하루가 언제 바뀌는지 알 수 있게, 다음 하루가 시작되는 시각을 더해요.
create or replace function public.invite_preview(p_code text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'kind', i.kind,
    'inviter_nickname', p.nickname,
    'challenge_id', i.challenge_id,
    'valid', s.state = 'open',
    'state', s.state,
    'gathered', case when c.id is not null then
      (select count(*) from challenge_members g where g.challenge_id = c.id and g.accept = 'accepted') end,
    'app_label', m.app_label,
    'app_package', m.app_package,
    'days', c.days,
    'criterion', c.criterion,
    'bet', c.bet,
    'day_start_at', case when c.day_start_min is not null then
      day_start_at(day_key_at(now(), c.tz, c.day_start_min) + 1, c.tz, c.day_start_min) end,
    'card', case when i.card_at is not null then 'invite-cards/' || i.code || '.jpg' end
  )
  from invites i
  join profiles p on p.id = i.inviter
  left join challenges c on c.id = i.challenge_id
  left join challenge_members m on m.challenge_id = c.id and m.user_id = c.creator
  cross join lateral (select case
    when i.canceled_at is not null or i.expires_at <= now() or p.deleted_at is not null then 'closed'
    when c.id is not null and c.status in ('waiting', 'active', 'finished') then 'started'
    when c.id is not null and c.status <> 'sent' then 'closed'
    when i.max_uses is not null and i.used >= i.max_uses then 'closed'
    when c.room and challenge_taken(c.id) >= c.seats then 'full'
    else 'open' end as state) s
  where i.code = upper(p_code);
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'day_key_at(timestamptz, text, int)', 'day_start_at(date, text, int)', 'set_challenge_day_start()',
    'challenge_schedule(uuid, timestamptz)', 'unlock_vote(uuid, uuid, boolean, timestamptz)', 'invite_preview(text)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;
