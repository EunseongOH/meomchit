-- 도전 초대를 하나로 합쳐요. 먼저 도전을 만들고(room), 시작하기 전까지 연결된 사람과 링크로 온 사람을 한곳에 모아요.
-- 예전 앱이 만드는 1:1, 여럿이, 링크 도전은 room = false로 남아서 지금까지처럼 동작해요.

alter table public.challenges
  add column room boolean not null default false,
  add column seats int not null default 6,             -- 만든 사람을 포함한 자리 수. 여럿이 만들 수 없으면 둘이서만 해요
  add column reminded_at timestamptz,                  -- 시작하라고 알린 시각
  add column removed uuid[] not null default '{}';     -- 만든 사람이 뺀 사람. 링크로 다시 들어올 수 없어요

alter table public.challenge_members
  add column via text not null default 'invite' check (via in ('maker', 'invite', 'link')),
  add column invited_at timestamptz not null default now(),
  add column joined_at timestamptz;

-- 거절한 사람은 자리를 차지하지 않아요.
create or replace function public.challenge_taken(p_id uuid) returns int
language sql stable security definer set search_path = public as $$
  select count(*)::int from challenge_members where challenge_id = p_id and accept <> 'declined';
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
  if app_in_challenge(p_user, p_app) then raise exception 'APP_IN_OTHER_CHALLENGE'; end if;
  insert into challenges (id, kind, creator, days, criterion, bet, room, seats)
  values (v_id, 'group', p_user, p_days, p_criterion, nullif(trim(p_bet), ''), true, 2);
  insert into challenge_members (challenge_id, user_id, app_package, app_label, daily_goal, baseline_avg, accept, via, joined_at)
  values (v_id, p_user, p_app, p_app_label, p_goal, p_baseline, 'accepted', 'maker', now());
  return v_id;
end;
$$;

-- 만든 사람이 아직 모으는 중인 도전인지 확인하고 잠가요.
create or replace function public.challenge_lock_room(p_user uuid, p_id uuid) returns challenges
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
begin
  select * into c from challenges where id = p_id for update;
  if not found or c.creator <> p_user or not c.room then raise exception 'BAD_REQUEST'; end if;
  if c.status in ('waiting', 'active', 'finished') then raise exception 'ALREADY_STARTED'; end if;
  if c.status <> 'sent' then raise exception 'CHALLENGE_EXPIRED'; end if;
  return c;
end;
$$;

-- 연결된 사람 한 명 초대. p_many는 여럿이 도전을 만들 수 있는지예요(함수가 기능 키로 확인해서 넘겨요).
create or replace function public.challenge_invite(p_user uuid, p_id uuid, p_member uuid, p_many boolean) returns void
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  v_accept text;
  v_taken int;
begin
  c := challenge_lock_room(p_user, p_id);
  if p_member = p_user or not is_friend(p_user, p_member) or is_blocked(p_user, p_member) then raise exception 'FRIEND_REQUIRED'; end if;
  select accept into v_accept from challenge_members where challenge_id = p_id and user_id = p_member;
  if v_accept in ('pending', 'accepted') then return; end if;
  v_taken := challenge_taken(p_id);
  if v_taken >= 2 and not p_many then raise exception 'FEATURE_LOCKED'; end if;
  if v_taken >= 6 then raise exception 'GROUP_FULL'; end if;
  update challenges set seats = case when p_many then 6 else 2 end, removed = array_remove(removed, p_member) where id = p_id;
  insert into challenge_members (challenge_id, user_id) values (p_id, p_member)
  on conflict (challenge_id, user_id) do update set accept = 'pending', via = 'invite', invited_at = now();
  insert into notify_queue (user_id, type, payload)
  values (p_member, 'challenge_received', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user, 'days', c.days));
end;
$$;

-- 도전 링크. 한 도전에는 링크가 하나고, 도전을 모으는 7일 동안 열 수 있어요.
create or replace function public.challenge_link(p_user uuid, p_id uuid, p_many boolean) returns invites
language plpgsql security definer set search_path = public as $$
declare
  c challenges;
  r invites;
begin
  c := challenge_lock_room(p_user, p_id);
  if challenge_taken(p_id) >= 2 and not p_many then raise exception 'FEATURE_LOCKED'; end if;
  update challenges set via_link = true, seats = case when p_many then 6 else 2 end where id = p_id;
  select * into r from invites where challenge_id = p_id and inviter = p_user and canceled_at is null and expires_at > now()
  order by created_at desc limit 1;
  if found then return r; end if;
  insert into invites (code, kind, inviter, challenge_id, expires_at)
  values (new_invite_code(), 'challenge', p_user, p_id, c.created_at + interval '7 days')
  returning * into r;
  return r;
end;
$$;

-- 시작 시각을 정해요. 모으던 도전은 답하지 않은 사람을 빼고, 둘이면 1:1, 셋부터 여럿이 도전이 돼요.
create or replace function public.challenge_schedule(p_id uuid, p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_start timestamptz;
  v_days int;
begin
  if (select room and status = 'sent' from challenges where id = p_id) then
    delete from notify_queue q using challenge_members m
    where m.challenge_id = p_id and m.accept = 'pending' and q.user_id = m.user_id and q.sent_at is null
      and q.type = 'challenge_received' and q.payload ->> 'challenge_id' = p_id::text;
    delete from challenge_members where challenge_id = p_id and accept = 'pending';
    update challenges set kind = case when challenge_taken(p_id) = 2 then 'duel' else 'group' end where id = p_id;
  end if;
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

-- 링크를 보내지 않았고 초대한 사람이 모두 답했으면 바로 시작해요.
-- 한 명씩 초대하는 사이에 먼저 시작되지 않게, 마지막으로 초대한 뒤 10분은 기다려요.
create or replace function public.challenge_settle(p_id uuid, p_now timestamptz default now()) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if exists (
    select 1 from challenges c where c.id = p_id and c.room and c.status = 'sent' and not c.via_link
      and (select count(*) from challenge_members m where m.challenge_id = c.id and m.accept = 'accepted') >= 2
      and not exists (select 1 from challenge_members m where m.challenge_id = c.id and m.accept = 'pending')
      and (select max(m.invited_at) from challenge_members m where m.challenge_id = c.id) <= p_now - interval '10 minutes'
  ) then
    perform challenge_schedule(p_id, p_now);
    return true;
  end if;
  return false;
end;
$$;

-- 참가자 한 명의 수락 처리. 받은 초대는 모두 7일 동안 답할 수 있어요.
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
  if app_in_challenge(p_user, p_app, p_id) then raise exception 'APP_IN_OTHER_CHALLENGE'; end if;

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

-- 수락하거나 거절해요. 모으는 도전은 시작 전이면 참여한 뒤에도 취소할 수 있어요.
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
  if c.creator = p_user then raise exception 'BAD_REQUEST'; end if;
  update challenge_members set accept = 'declined', app_package = null, app_label = null, daily_goal = null, baseline_avg = null, joined_at = null
  where challenge_id = p_id and user_id = p_user and (accept = 'pending' or (c.room and accept = 'accepted'));
  if not found then return; end if;
  if not c.room and c.kind = 'duel' then
    update challenges set status = 'canceled' where id = p_id and status = 'sent';
  end if;
  insert into notify_queue (user_id, type, payload)
  values (c.creator, 'challenge_declined', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user));
  perform challenge_settle(p_id, p_now);
end;
$$;

-- 만든 사람이 시작 전에 한 명을 빼거나 보낸 초대를 거둬요. 참여했던 사람에게만 알려요.
create or replace function public.challenge_remove(p_user uuid, p_id uuid, p_member uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_accept text;
begin
  perform challenge_lock_room(p_user, p_id);
  if p_member = p_user then raise exception 'BAD_REQUEST'; end if;
  delete from challenge_members where challenge_id = p_id and user_id = p_member returning accept into v_accept;
  if v_accept is null then return; end if;
  delete from notify_queue where user_id = p_member and sent_at is null and type = 'challenge_received'
    and payload ->> 'challenge_id' = p_id::text;
  if v_accept = 'accepted' then
    update challenges set removed = array_append(removed, p_member) where id = p_id;
    insert into notify_queue (user_id, type, payload)
    values (p_member, 'challenge_removed', jsonb_build_object('challenge_id', p_id, 'actor_id', p_user));
  end if;
  perform challenge_settle(p_id);
end;
$$;

-- 만든 사람이 먼저 시작해요. 모으는 도전은 둘부터, 예전 여럿이 도전은 셋부터예요.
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
  if v_accepted < (case when c.room then 2 else 3 end) then raise exception 'NOT_ENOUGH_MEMBERS'; end if;
  delete from challenge_members where challenge_id = p_id and accept = 'pending';
  perform challenge_schedule(p_id, p_now);
end;
$$;

-- 5분마다: 모두 답한 도전 시작, 시작을 잊은 사람에게 알리기, 7일이 지난 도전 정리(모인 사람끼리 시작하거나 취소).
create or replace function public.expire_challenge_invites(p_now timestamptz default now()) returns int
language plpgsql security definer set search_path = public as $$
declare
  c record;
  v_accepted int;
  v_n int := 0;
begin
  if not pg_try_advisory_xact_lock(hashtext('expire_challenge_invites')) then return 0; end if;

  for c in
    select id, creator, room, kind, created_at + interval '7 days' <= p_now as over
    from challenges where status = 'sent' and (room or created_at + interval '7 days' <= p_now)
    for update skip locked
  loop
    if c.over then
      select count(*) into v_accepted from challenge_members where challenge_id = c.id and accept = 'accepted';
      if c.kind = 'group' and v_accepted >= (case when c.room then 2 else 3 end) then
        delete from challenge_members where challenge_id = c.id and accept = 'pending';
        perform challenge_schedule(c.id, p_now);
      else
        update challenges set status = 'canceled' where id = c.id;
        insert into notify_queue (user_id, type, payload)
        select m.user_id, 'challenge_expired', jsonb_build_object('challenge_id', c.id)
        from challenge_members m where m.challenge_id = c.id and m.accept = 'accepted';
        v_n := v_n + 1;
      end if;
    else
      perform challenge_settle(c.id, p_now);
    end if;
  end loop;

  with ready as (
    update challenges ch set reminded_at = p_now
    where ch.room and ch.status = 'sent' and ch.reminded_at is null
      and (select count(*) from challenge_members m where m.challenge_id = ch.id and m.accept = 'accepted') >= 2
      and (select max(m.joined_at) from challenge_members m where m.challenge_id = ch.id) <= p_now - interval '1 day'
    returning ch.id, ch.creator
  )
  insert into notify_queue (user_id, type, payload)
  select r.creator, 'challenge_ready', jsonb_build_object('challenge_id', r.id,
    'count', (select count(*) from challenge_members m where m.challenge_id = r.id and m.accept = 'accepted'))
  from ready r;
  return v_n;
end;
$$;

-- 참여하기 전에 내가 차단한 사람이 있는지 알려요. 차단당한 사실은 알리지 않아요.
create or replace function public.challenge_has_blocked(p_user uuid, p_id uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from challenge_members m join blocks b on b.blocker = p_user and b.blocked = m.user_id
                 where m.challenge_id = p_id and m.accept <> 'declined');
$$;

-- 초대 수락. 목록 초대와 링크 초대를 모두 받아도 한 자리로 합치고, 거절했던 사람도 시작 전이면 다시 참여해요.
-- p_connect_only: 늦게 연 도전 링크에서 만든 사람과 연결만 해요.
drop function public.accept_invite(uuid, text, text, text, int, numeric);
create function public.accept_invite(
  p_user uuid, p_code text, p_app text default null, p_app_label text default null,
  p_goal int default null, p_baseline numeric default null, p_connect_only boolean default false
) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  inv invites;
  c challenges;
  inviter_ok boolean;
  v_accept text;
begin
  select * into inv from invites where code = upper(p_code) for update;
  if not found or inv.expires_at < now() then raise exception 'INVITE_EXPIRED'; end if;
  if inv.canceled_at is not null then raise exception 'INVITE_CANCELED'; end if;
  if inv.inviter = p_user then raise exception 'INVITE_SELF'; end if;
  select deleted_at is null into inviter_ok from profiles where id = inv.inviter;
  if not coalesce(inviter_ok, false) then raise exception 'INVITE_CANCELED'; end if;
  if is_blocked(inv.inviter, p_user) then raise exception 'INVITE_BLOCKED'; end if;
  if not p_connect_only and inv.max_uses is not null and inv.used >= inv.max_uses then raise exception 'INVITE_TAKEN'; end if;
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then raise exception 'PROFILE_REQUIRED'; end if;

  insert into friendships (user_a, user_b) values (least(inv.inviter, p_user), greatest(inv.inviter, p_user))
  on conflict do nothing;
  if found then
    insert into notify_queue (user_id, type, payload)
    values (inv.inviter, 'friend_joined', jsonb_build_object('actor_id', p_user));
  end if;

  if inv.kind = 'challenge' and not p_connect_only then
    select * into c from challenges where id = inv.challenge_id for update;
    if p_user = any (c.removed) then raise exception 'INVITE_CANCELED'; end if;
    select accept into v_accept from challenge_members where challenge_id = inv.challenge_id and user_id = p_user;
    if v_accept is distinct from 'accepted' then
      if c.status <> 'sent' then raise exception 'ALREADY_STARTED'; end if;
      if coalesce(v_accept, 'declined') = 'declined' then
        if challenge_taken(inv.challenge_id) >= c.seats then raise exception 'GROUP_FULL'; end if;
        insert into challenge_members (challenge_id, user_id, via) values (inv.challenge_id, p_user, 'link')
        on conflict (challenge_id, user_id) do update set accept = 'pending', via = 'link', invited_at = now();
      end if;
      perform challenge_join(p_user, inv.challenge_id, p_app, p_app_label, p_goal, p_baseline);
    end if;
  end if;

  if not p_connect_only then update invites set used = used + 1 where code = inv.code; end if;
  return jsonb_build_object('kind', inv.kind, 'inviter', inv.inviter, 'challenge_id', inv.challenge_id);
end;
$$;

-- 미리 보기에 지금 모인 사람 수와 상태(open, full, started, closed)를 더해요.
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

-- 차단하면, 둘 중 한 사람이 모으는 중인 도전에서도 빠져요.
create or replace function public.friend_block(p_user uuid, p_other uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  r record;
begin
  if p_user = p_other then raise exception 'BAD_REQUEST'; end if;
  insert into blocks (blocker, blocked) values (p_user, p_other) on conflict do nothing;
  perform friend_remove(p_user, p_other);
  for r in
    delete from challenge_members m using challenges c
    where c.id = m.challenge_id and c.room and c.status = 'sent'
      and ((c.creator = p_user and m.user_id = p_other) or (c.creator = p_other and m.user_id = p_user))
    returning m.challenge_id
  loop
    perform challenge_settle(r.challenge_id);
  end loop;
  delete from notify_queue where user_id = p_user and sent_at is null and payload ->> 'actor_id' = p_other::text;
end;
$$;

-- 탈퇴. 모으는 중인 도전은 만든 사람이면 없애고, 참여한 사람이면 빠져요. 나머지는 이전과 같아요.
create or replace function public.account_delete(p_user uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  r record;
begin
  update profiles set deleted_at = now(), nickname = null, record_device_id = null
  where id = p_user and deleted_at is null;
  if not found then return; end if;

  for r in
    select c.id, c.kind, c.room, c.status, c.creator from challenges c
    join challenge_members m on m.challenge_id = c.id and m.user_id = p_user and m.accept <> 'declined'
    where c.status in ('sent', 'waiting', 'active')
  loop
    if r.room and r.status = 'sent' and r.creator <> p_user then
      delete from challenge_members where challenge_id = r.id and user_id = p_user;
      insert into notify_queue (user_id, type, payload) values (r.creator, 'member_left', jsonb_build_object('challenge_id', r.id));
      perform challenge_settle(r.id);
      continue;
    end if;
    if r.kind = 'duel' or (r.room and r.status = 'sent') then
      update challenges set status = 'void' where id = r.id and status in ('sent', 'waiting', 'active');
    else
      update challenge_members set forfeited_at = now() where challenge_id = r.id and user_id = p_user and forfeited_at is null;
    end if;
    insert into notify_queue (user_id, type, payload)
    select m.user_id, case when r.kind = 'duel' or (r.room and r.status = 'sent') then 'challenge_void' else 'member_left' end,
           jsonb_build_object('challenge_id', r.id)
    from challenge_members m
    where m.challenge_id = r.id and m.user_id <> p_user and m.accept <> 'declined';
  end loop;

  delete from friendships where user_a = p_user or user_b = p_user;
  delete from blocks where blocker = p_user or blocked = p_user;
  update unlock_requests set status = 'canceled' where requester = p_user and status = 'pending';
  update invites set canceled_at = now() where inviter = p_user and canceled_at is null;
  delete from devices where user_id = p_user;
  delete from notify_queue where user_id = p_user and sent_at is null;
end;
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'challenge_taken(uuid)', 'challenge_open(uuid, int, text, text, text, text, int, numeric)', 'challenge_lock_room(uuid, uuid)',
    'challenge_invite(uuid, uuid, uuid, boolean)', 'challenge_link(uuid, uuid, boolean)', 'challenge_settle(uuid, timestamptz)',
    'challenge_remove(uuid, uuid, uuid)', 'challenge_has_blocked(uuid, uuid)',
    'accept_invite(uuid, text, text, text, int, numeric, boolean)', 'invite_preview(text)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;
