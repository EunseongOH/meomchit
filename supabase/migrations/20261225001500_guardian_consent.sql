-- 만 14세 미만 가입의 보호자 동의(개인정보 보호법 제22조의2). 보호자가 동의 여부를 표시하고, 확인한 사실을 문자로 알려요
-- (시행령 제17조의2). 자녀는 동의를 받기 전에는 계정이 없어서, 부탁은 휴대폰이 가진 비밀 값으로 확인해요.

alter table public.profiles add column under14 boolean not null default false;

create table public.guardian_requests (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,                    -- 보호자에게 보내는 링크
  secret_hash text not null,                    -- 부탁한 휴대폰만 답을 볼 수 있어요
  ip_hash text,                                 -- 너무 많이 만드는 것만 막아요
  asked_user uuid references public.profiles (id) on delete set null,   -- 초대한 사람에게 바로 부탁했을 때
  asked_at timestamptz,
  status text not null default 'pending' check (status in ('pending', 'agreed', 'refused', 'canceled')),
  child_user uuid unique references auth.users (id) on delete cascade,  -- 가입하면 채워요
  expires_at timestamptz not null default now() + interval '7 days',
  answered_at timestamptz,
  created_at timestamptz not null default now()
);

-- 보호자의 이름과 번호는 동의 기록과 확인 문자에만 써요. 알림이나 광고가 읽는 표와 나눠 둬요.
create table public.guardian_consents (
  request_id uuid primary key references public.guardian_requests (id) on delete cascade,
  guardian_name text not null check (char_length(guardian_name) between 2 and 20),
  guardian_phone text not null check (guardian_phone ~ '^01[016789][0-9]{7,8}$'),
  version text not null,                        -- 동의한 안내문 버전
  manage_token text not null unique,            -- 문자로 보낸 "동의 내용 보기, 취소하기" 링크
  agreed_at timestamptz not null default now()
);

-- 문자를 보낸 횟수. 번호 대신 알아볼 수 없는 값만 이틀 동안 둬요.
create table public.guardian_sms (
  id bigserial primary key,
  phone_hash text not null,
  request_id uuid not null,
  at timestamptz not null default now()
);
create index on public.guardian_sms (phone_hash, at);
create index on public.guardian_requests (ip_hash, created_at);
create index on public.guardian_requests (asked_user, status);

alter table public.guardian_requests enable row level security;
alter table public.guardian_consents enable row level security;
alter table public.guardian_sms enable row level security;
revoke all on public.guardian_requests, public.guardian_consents, public.guardian_sms from anon, authenticated;
revoke all on sequence public.guardian_sms_id_seq from anon, authenticated;
-- 초대한 사람은 자기에게 온 부탁이 있는지만 봐요. 링크와 비밀 값은 보이지 않아요.
grant select (id, status, asked_user, expires_at, created_at) on public.guardian_requests to authenticated;
create policy guardian_requests_asked on public.guardian_requests for select to authenticated
  using (asked_user = auth.uid());

create or replace function public.guardian_ask(p_code text, p_secret_hash text, p_ip_hash text) returns guardian_requests
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
begin
  if (select count(*) from guardian_requests where ip_hash = p_ip_hash and created_at > now() - interval '1 day') >= 30 then
    raise exception 'REQUEST_COOLDOWN';
  end if;
  insert into guardian_requests (code, secret_hash, ip_hash) values (p_code, p_secret_hash, p_ip_hash) returning * into r;
  return r;
end;
$$;

-- 초대한 사람에게 바로 부탁해요. 한 시간 안에 다시 누르면 알림을 또 보내지 않아요.
create or replace function public.guardian_ask_inviter(p_id uuid, p_secret_hash text, p_invite text) returns void
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
  v_inviter uuid;
begin
  select * into r from guardian_requests where id = p_id and secret_hash = p_secret_hash for update;
  if not found or r.status <> 'pending' or r.expires_at < now() then raise exception 'GUARDIAN_CLOSED'; end if;
  select p.id into v_inviter from invites i join profiles p on p.id = i.inviter
  where i.code = upper(p_invite) and i.canceled_at is null and p.deleted_at is null and not p.under14;
  if v_inviter is null then raise exception 'GUARDIAN_CANNOT_ASK'; end if;
  if r.asked_user = v_inviter and r.asked_at > now() - interval '1 hour' then return; end if;
  update guardian_requests set asked_user = v_inviter, asked_at = now() where id = p_id;
  insert into notify_queue (user_id, type, payload) values (v_inviter, 'guardian_asked', '{}');
end;
$$;

-- 보호자의 답. p_by는 앱에서 답할 때 그 사람이고, 링크로 답하면 비어 있어요.
create or replace function public.guardian_answer(
  p_id uuid, p_by uuid, p_agree boolean, p_name text, p_phone text, p_phone_hash text, p_version text, p_token text
) returns void
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
begin
  select * into r from guardian_requests where id = p_id for update;
  if not found or (p_by is not null and (r.asked_user is distinct from p_by or exists (select 1 from profiles where id = p_by and under14))) then
    raise exception 'GUARDIAN_CLOSED';
  end if;
  if r.status <> 'pending' or r.expires_at < now() then raise exception 'GUARDIAN_CLOSED'; end if;
  if not p_agree then
    update guardian_requests set status = 'refused', answered_at = now() where id = p_id;
    return;
  end if;
  if (select count(*) from guardian_sms where phone_hash = p_phone_hash and at > now() - interval '1 day') >= 5
     or (select count(*) from guardian_sms where request_id = p_id and at > now() - interval '1 day') >= 5 then
    raise exception 'SMS_LIMIT';
  end if;
  insert into guardian_sms (phone_hash, request_id) values (p_phone_hash, p_id);
  insert into guardian_consents (request_id, guardian_name, guardian_phone, version, manage_token)
  values (p_id, p_name, p_phone, p_version, p_token);
  update guardian_requests set status = 'agreed', answered_at = now() where id = p_id;
end;
$$;

-- 확인 문자를 보내지 못하면 동의가 끝난 게 아니라서 되돌려요.
create or replace function public.guardian_undo(p_id uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  delete from guardian_consents where request_id = p_id;
  update guardian_requests set status = 'pending', answered_at = null where id = p_id and status = 'agreed' and child_user is null;
end;
$$;

-- 자녀가 로그인한 뒤 가입할 때 동의를 자기 계정에 이어요. 한 동의로 한 계정만 만들 수 있어요.
create or replace function public.guardian_claim(p_user uuid, p_id uuid, p_secret_hash text) returns void
language plpgsql security definer set search_path = public as $$
begin
  update guardian_requests set child_user = p_user
  where id = p_id and secret_hash = p_secret_hash and status = 'agreed'
    and (child_user is null or child_user = p_user) and answered_at > now() - interval '30 days'
    and exists (select 1 from guardian_consents c where c.request_id = p_id);
  if not found then raise exception 'GUARDIAN_REQUIRED'; end if;
end;
$$;

-- 문자 링크에서 보는 동의 내용. 이름과 번호는 일부만 보여줘요.
create or replace function public.guardian_view(p_token text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('status', r.status, 'agreed_at', c.agreed_at, 'version', c.version,
    'name', left(c.guardian_name, 1) || repeat('*', char_length(c.guardian_name) - 1),
    'phone', left(c.guardian_phone, 3) || '-****-' || right(c.guardian_phone, 4),
    'joined', r.child_user is not null)
  from guardian_consents c join guardian_requests r on r.id = c.request_id where c.manage_token = p_token;
$$;

-- 동의 취소. 보호자의 이름과 번호를 바로 지우고, 지워야 할 자녀 계정을 돌려줘요.
create or replace function public.guardian_cancel(p_token text) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_id uuid;
  v_child uuid;
begin
  select r.id, r.child_user into v_id, v_child
  from guardian_consents c join guardian_requests r on r.id = c.request_id where c.manage_token = p_token for update of r;
  if v_id is null then raise exception 'GUARDIAN_CLOSED'; end if;
  update guardian_requests set status = 'canceled', answered_at = now() where id = v_id;
  -- 가입했으면 계정을 다 지운 뒤에 기록이 함께 지워져요. 중간에 실패해도 같은 링크로 다시 할 수 있어요.
  if v_child is null then delete from guardian_consents where request_id = v_id; end if;
  return v_child;
end;
$$;

-- 답이 없거나 쓰지 않은 부탁, 문자 횟수 정리
create or replace function public.cleanup_guardian(p_now timestamptz default now()) returns void
language sql security definer set search_path = public as $$
  delete from guardian_requests where child_user is null
    and coalesce(answered_at, expires_at) < p_now - interval '30 days';
  delete from guardian_sms where at < p_now - interval '2 days';
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'guardian_ask(text, text, text)', 'guardian_ask_inviter(uuid, text, text)',
    'guardian_answer(uuid, uuid, boolean, text, text, text, text, text)', 'guardian_undo(uuid)', 'guardian_claim(uuid, uuid, text)',
    'guardian_view(text)', 'guardian_cancel(text)', 'cleanup_guardian(timestamptz)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;

select cron.schedule('cleanup_guardian', '10 18 * * *', 'select public.cleanup_guardian()');
