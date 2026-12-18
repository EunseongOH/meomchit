-- 5단계 친구: 초대 링크, 친구 맺기와 끊기, 차단, 응원, 신고. 개발 스펙 7.1.
-- 상태를 바꾸는 일은 SQL 함수 하나 안에서 끝내서, 동시에 두 명이 수락해도 한 번만 처리돼요.

-- 친구 수 한도. 지금은 한도가 없고(개발 스펙 13장 미정), 나중에 설정값만 바꿔요.
insert into public.features (key, kind, overflow) values ('friends.max', 'limit', 'block_new') on conflict do nothing;
insert into public.plan_features (plan_id, feature_key, enabled, limit_value) values
  ('free', 'friends.max', true, null), ('plus', 'friends.max', true, null)
on conflict do nothing;

-- 사용자 기준 오늘 날짜 키(하루 시작 시간과 시간대 반영). 앱의 dayKey()와 같은 규칙이에요.
create or replace function public.user_day_key(p_user uuid, p_at timestamptz default now()) returns date
language sql stable security definer set search_path = public as $$
  select ((p_at at time zone coalesce(p.tz, 'Asia/Seoul')) - make_interval(mins => coalesce(p.day_start_min, 240)))::date
  from profiles p where p.id = p_user;
$$;

-- 헷갈리는 글자(0, O, 1, I, L)를 뺀 8자 코드
create or replace function public.new_invite_code() returns text
language plpgsql volatile as $$
declare
  alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  v_code text;
begin
  loop
    v_code := '';
    for i in 1..8 loop
      v_code := v_code || substr(alphabet, 1 + floor(random() * length(alphabet))::int, 1);
    end loop;
    exit when not exists (select 1 from invites where invites.code = v_code);
  end loop;
  return v_code;
end;
$$;

create or replace function public.create_invite(p_user uuid, p_kind text, p_challenge uuid default null, p_max_uses int default null)
returns invites
language plpgsql security definer set search_path = public as $$
declare
  r invites;
begin
  if not exists (select 1 from profiles where id = p_user and deleted_at is null) then
    raise exception 'PROFILE_REQUIRED';
  end if;
  insert into invites (code, kind, inviter, challenge_id, max_uses, expires_at)
  values (new_invite_code(), p_kind, p_user, p_challenge, p_max_uses, now() + interval '7 days')
  returning * into r;
  return r;
end;
$$;

-- 초대 수락: 친구 맺기. 도전 초대의 참가 처리는 도전 단계에서 이 함수에 더해요.
create or replace function public.accept_invite(p_user uuid, p_code text) returns jsonb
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
  update invites set used = used + 1 where code = inv.code;
  return jsonb_build_object('kind', inv.kind, 'inviter', inv.inviter, 'challenge_id', inv.challenge_id);
end;
$$;

-- 친구 끊기. 둘 사이의 진행 중이거나 시작 전인 1:1 도전은 무효로 해요.
create or replace function public.friend_remove(p_user uuid, p_other uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  c record;
begin
  delete from friendships where user_a = least(p_user, p_other) and user_b = greatest(p_user, p_other);
  for c in
    select ch.id from challenges ch
    where ch.kind = 'duel' and ch.status in ('sent', 'waiting', 'active')
      and exists (select 1 from challenge_members m where m.challenge_id = ch.id and m.user_id = p_user)
      and exists (select 1 from challenge_members m where m.challenge_id = ch.id and m.user_id = p_other)
  loop
    update challenges set status = 'void' where id = c.id and status in ('sent', 'waiting', 'active');
    insert into notify_queue (user_id, type, payload)
    values (p_other, 'challenge_void', jsonb_build_object('challenge_id', c.id));
  end loop;
end;
$$;

-- 차단: 친구 끊기와 같고, 서로 초대와 응원을 받을 수 없어요. 차단 사실은 알리지 않아요.
create or replace function public.friend_block(p_user uuid, p_other uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if p_user = p_other then raise exception 'BAD_REQUEST'; end if;
  insert into blocks (blocker, blocked) values (p_user, p_other) on conflict do nothing;
  perform friend_remove(p_user, p_other);
  -- 차단한 사람에게 보낼 대기 중 알림은 지워요.
  delete from notify_queue where user_id = p_user and sent_at is null and payload ->> 'actor_id' = p_other::text;
end;
$$;

-- 응원: 친구에게 하루 1번(보내는 사람의 날짜 기준)
create or replace function public.cheer_send(p_user uuid, p_to uuid, p_text text, p_challenge uuid default null) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid := gen_random_uuid();
begin
  if not is_friend(p_user, p_to) or is_blocked(p_user, p_to) then raise exception 'FRIEND_REQUIRED'; end if;
  begin
    insert into cheers (id, from_user, to_user, challenge_id, text, day_key)
    values (v_id, p_user, p_to, p_challenge, p_text, user_day_key(p_user));
  exception when unique_violation then
    raise exception 'CHEER_LIMIT';
  end;
  insert into notify_queue (user_id, type, payload)
  values (p_to, 'cheer', jsonb_build_object('actor_id', p_user, 'cheer_id', v_id));
  return v_id;
end;
$$;

-- 초대 미리 보기(공개). 닉네임과 초대 종류만 돌려줘요.
create or replace function public.invite_preview(p_code text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'kind', i.kind,
    'inviter_nickname', p.nickname,
    'challenge_id', i.challenge_id,
    'valid', i.canceled_at is null and i.expires_at > now() and p.deleted_at is null
      and (i.max_uses is null or i.used < i.max_uses)
  )
  from invites i join profiles p on p.id = i.inviter
  where i.code = upper(p_code);
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'user_day_key(uuid, timestamptz)', 'create_invite(uuid, text, uuid, int)', 'accept_invite(uuid, text)',
    'friend_remove(uuid, uuid)', 'friend_block(uuid, uuid)', 'cheer_send(uuid, uuid, text, uuid)', 'invite_preview(text)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;
