-- 4단계 계정: 기기 등록, 네이버 로그인 연결, 탈퇴, 정리. 개발 스펙 7.1, 8.1, 8.6.
-- 쓰기는 Edge Function(service role)만 불러요. 일반 사용자에게는 실행 권한을 주지 않아요.

-- 네이버는 Supabase 기본 공급자가 없어서 auth-naver 함수가 사용자를 만들어요(8.1의 2안).
create table public.naver_identities (
  naver_id text primary key,
  user_id uuid not null unique references auth.users (id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table public.naver_identities enable row level security;

-- 기기를 등록하고 기록 기기로 정해요. 이전 기록 기기가 다르면 그 기기 id를 돌려주고 푸시를 큐에 넣어요.
create or replace function public.register_device(
  p_user uuid, p_device uuid, p_fcm_token text, p_platform text, p_app_version text
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_prev uuid;
begin
  select record_device_id into v_prev from profiles where id = p_user and deleted_at is null for update;
  if not found then
    raise exception 'PROFILE_REQUIRED' using errcode = 'P0001';
  end if;

  insert into devices (id, user_id, fcm_token, platform, app_version, last_seen_at)
  values (p_device, p_user, p_fcm_token, coalesce(p_platform, 'android'), p_app_version, now())
  on conflict (id) do update
    set user_id = excluded.user_id, fcm_token = excluded.fcm_token, platform = excluded.platform,
        app_version = excluded.app_version, last_seen_at = now();

  update profiles set record_device_id = p_device where id = p_user;

  if v_prev is not null and v_prev <> p_device then
    insert into notify_queue (user_id, type, payload)
    values (p_user, 'other_device_login', jsonb_build_object('device_id', v_prev));
    return v_prev;
  end if;
  return null;
end;
$$;

-- 탈퇴(8.6). 닉네임을 바로 "알 수 없음"으로 바꾸고, 도전과 친구 관계를 정리해요.
-- auth.users와 백업 파일은 30일 뒤 cleanup_deleted_accounts가 지워요.
create or replace function public.account_delete(p_user uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  r record;
begin
  update profiles set deleted_at = now(), nickname = null, record_device_id = null
  where id = p_user and deleted_at is null;
  if not found then return; end if;

  -- 진행 중이거나 시작 전인 1:1 도전은 무효, 여럿이 도전은 기권
  for r in
    select c.id, c.kind from challenges c
    join challenge_members m on m.challenge_id = c.id and m.user_id = p_user
    where c.status in ('sent', 'waiting', 'active')
  loop
    if r.kind = 'duel' then
      update challenges set status = 'void' where id = r.id and status in ('sent', 'waiting', 'active');
    else
      update challenge_members set forfeited_at = now() where challenge_id = r.id and user_id = p_user and forfeited_at is null;
    end if;
    insert into notify_queue (user_id, type, payload)
    select m.user_id, case when r.kind = 'duel' then 'challenge_void' else 'member_left' end,
           jsonb_build_object('challenge_id', r.id)
    from challenge_members m
    where m.challenge_id = r.id and m.user_id <> p_user;
  end loop;

  delete from friendships where user_a = p_user or user_b = p_user;
  delete from blocks where blocker = p_user or blocked = p_user;
  update unlock_requests set status = 'canceled' where requester = p_user and status = 'pending';
  update invites set canceled_at = now() where inviter = p_user and canceled_at is null;
  delete from devices where user_id = p_user;
  delete from notify_queue where user_id = p_user and sent_at is null;
end;
$$;

-- 매일 정리(7.2 cleanup의 계정 부분). 지운 사용자 id를 돌려줘서 함수가 Storage 파일도 지우게 해요.
create or replace function public.cleanup_deleted_accounts() returns setof uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid;
begin
  delete from processed_requests where at < now() - interval '30 days';
  for v_id in select id from profiles where deleted_at < now() - interval '30 days' loop
    delete from auth.users where id = v_id;
    return next v_id;
  end loop;
end;
$$;

revoke all on function public.register_device(uuid, uuid, text, text, text) from public, anon, authenticated;
revoke all on function public.account_delete(uuid) from public, anon, authenticated;
revoke all on function public.cleanup_deleted_accounts() from public, anon, authenticated;
grant execute on function public.register_device(uuid, uuid, text, text, text) to service_role;
grant execute on function public.account_delete(uuid) to service_role;
grant execute on function public.cleanup_deleted_accounts() to service_role;

-- 백업과 내 정보 파일은 비공개 버킷에 두고 서명 URL로만 주고받아요.
do $$
begin
  if exists (select 1 from information_schema.tables where table_schema = 'storage' and table_name = 'buckets') then
    insert into storage.buckets (id, name, public) values ('backups', 'backups', false) on conflict (id) do nothing;
    insert into storage.buckets (id, name, public) values ('exports', 'exports', false) on conflict (id) do nothing;
  end if;
end;
$$;
