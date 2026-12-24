-- 만 14세 미만 가입의 보호자 동의(개인정보 보호법 제22조의2). 동의 내용을 적은 메일을 보내고, 보호자가 동의한다고
-- 답장하면 끝나요(시행령 제17조의2 제1항 제5호). 자녀는 동의를 받기 전에는 계정이 없어서, 부탁은 휴대폰이 가진 비밀 값으로 확인해요.

alter table public.profiles add column under14 boolean not null default false;

create table public.guardian_requests (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,                    -- 보호자에게 보내는 링크
  secret_hash text not null,                    -- 부탁한 휴대폰만 답을 볼 수 있어요
  ip_hash text,                                 -- 너무 많이 만드는 것만 막아요
  asked_user uuid references public.profiles (id) on delete set null,   -- 초대한 사람에게 바로 부탁했을 때
  asked_at timestamptz,
  status text not null default 'pending' check (status in ('pending', 'agreed', 'refused', 'canceled')),
  mail_hint text,                               -- 동의 메일을 보낸 주소의 일부(a**@naver.com). 답을 기다리는 동안만 있어요
  child_user uuid unique references auth.users (id) on delete cascade,  -- 가입하면 채워요
  expires_at timestamptz not null default now() + interval '7 days',
  answered_at timestamptz,
  created_at timestamptz not null default now()
);

-- 답장을 기다리는 동의 메일. 답이 오거나 기간이 지나면 지워요. 답장받는 주소에 reply_token이 들어 있어서,
-- 그 주소로 온 메일은 보호자의 메일함을 볼 수 있는 사람이 보낸 거예요.
create table public.guardian_mails (
  request_id uuid primary key references public.guardian_requests (id) on delete cascade,
  guardian_name text not null check (char_length(guardian_name) between 2 and 20),
  guardian_email text not null check (char_length(guardian_email) <= 254),
  version text not null,                        -- 메일에 적은 안내문 버전
  reply_token text not null unique,
  helps int not null default 0                  -- 뜻을 알 수 없는 답장에 다시 안내한 횟수
);

-- 보호자의 이름과 이메일은 동의 기록과 확인 메일에만 써요. 알림이나 광고가 읽는 표와 나눠 둬요.
create table public.guardian_consents (
  request_id uuid primary key references public.guardian_requests (id) on delete cascade,
  guardian_name text not null,
  guardian_email text not null,
  version text not null,
  reply_token text not null unique,             -- 같은 답장이 두 번 들어와도 한 번만 처리해요
  manage_token text not null unique,            -- 완료 메일의 "동의 내용 보기, 취소하기" 링크
  agreed_at timestamptz not null default now()
);

-- 메일을 보낸 횟수. 주소 대신 알아볼 수 없는 값만 이틀 동안 둬요.
create table public.guardian_mail_log (
  id bigserial primary key,
  email_hash text not null,
  request_id uuid not null,
  at timestamptz not null default now()
);
create index on public.guardian_mail_log (email_hash, at);
create index on public.guardian_mail_log (request_id, at);
create index on public.guardian_requests (ip_hash, created_at);
create index on public.guardian_requests (asked_user, status);

alter table public.guardian_requests enable row level security;
alter table public.guardian_consents enable row level security;
alter table public.guardian_mails enable row level security;
alter table public.guardian_mail_log enable row level security;
revoke all on public.guardian_requests, public.guardian_consents, public.guardian_mails, public.guardian_mail_log from anon, authenticated;
revoke all on sequence public.guardian_mail_log_id_seq from anon, authenticated;
-- 초대한 사람은 자기에게 온 부탁이 있는지만 봐요. 링크와 비밀 값은 보이지 않아요.
grant select (id, status, mail_hint, asked_user, expires_at, created_at) on public.guardian_requests to authenticated;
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

-- 답할 수 있는 부탁인지 확인하고 잠가요. p_by는 앱에서 답할 때 그 사람이고, 링크로 답하면 비어 있어요.
create or replace function public.guardian_open(p_id uuid, p_by uuid) returns guardian_requests
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
begin
  select * into r from guardian_requests where id = p_id for update;
  if not found or r.status <> 'pending' or r.expires_at < now()
     or (p_by is not null and (r.asked_user is distinct from p_by or exists (select 1 from profiles where id = p_by and under14))) then
    raise exception 'GUARDIAN_CLOSED';
  end if;
  return r;
end;
$$;

create or replace function public.guardian_refuse(p_id uuid, p_by uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  perform guardian_open(p_id, p_by);
  delete from guardian_mails where request_id = p_id;
  update guardian_requests set status = 'refused', answered_at = now(), mail_hint = null where id = p_id;
end;
$$;

-- 보낼 동의 메일을 준비해요.
-- 받는 사람이 그대로면 앞 메일에 답장해도 되게 답장 주소를 바꾸지 않아요.
create or replace function public.guardian_mail_start(
  p_id uuid, p_by uuid, p_name text, p_email text, p_hash text, p_version text, p_token text
) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
  m guardian_mails;
begin
  r := guardian_open(p_id, p_by);
  if (select count(*) from guardian_mail_log where email_hash = p_hash and at > now() - interval '1 day') >= 5
     or (select count(*) from guardian_mail_log where request_id = p_id and at > now() - interval '1 day') >= 5 then
    raise exception 'MAIL_LIMIT';
  end if;
  insert into guardian_mail_log (email_hash, request_id) values (p_hash, p_id);
  insert into guardian_mails as g (request_id, guardian_name, guardian_email, version, reply_token)
  values (p_id, p_name, p_email, p_version, p_token)
  on conflict (request_id) do update set guardian_name = excluded.guardian_name, guardian_email = excluded.guardian_email,
    version = excluded.version, helps = 0,
    reply_token = case when g.guardian_email = excluded.guardian_email and g.version = excluded.version
      then g.reply_token else excluded.reply_token end
  returning * into m;
  return jsonb_build_object('reply_token', m.reply_token, 'expires_at', r.expires_at);
end;
$$;

-- 메일을 보냈으면 어디로 보냈는지 일부만 남기고, 한 번도 못 보냈으면 이름과 주소를 지워요.
create or replace function public.guardian_mail_done(p_id uuid, p_ok boolean) returns text
language plpgsql security definer set search_path = public as $$
declare
  v_hint text;
begin
  if p_ok then
    update guardian_requests r set mail_hint = guardian_mask(m.guardian_email)
    from guardian_mails m where m.request_id = r.id and r.id = p_id and r.status = 'pending' returning r.mail_hint into v_hint;
  else
    delete from guardian_mails m using guardian_requests r where r.id = m.request_id and r.id = p_id and r.mail_hint is null;
  end if;
  return v_hint;
end;
$$;

create or replace function public.guardian_mask(p_email text) returns text
language sql immutable set search_path = public as $$
  select left(p_email, 1) || '***@' || split_part(p_email, '@', 2);
$$;

-- 보호자의 답장. p_agree가 비어 있으면 뜻을 알 수 없는 답장이에요. 같은 답장이 다시 와도 결과가 같아요.
create or replace function public.guardian_reply(p_reply text, p_agree boolean, p_manage text) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  m guardian_mails;
  c guardian_consents;
  v_open boolean;
begin
  select * into m from guardian_mails where reply_token = p_reply;
  if found then
    select status = 'pending' and expires_at >= now() into v_open from guardian_requests where id = m.request_id for update;
    -- 잠그는 사이에 같은 답장이 먼저 처리됐는지 다시 봐요.
    select * into m from guardian_mails where reply_token = p_reply for update;
  end if;
  if not found then
    select * into c from guardian_consents where reply_token = p_reply;
    if not found or not exists (select 1 from guardian_requests where id = c.request_id and status = 'agreed') then
      return jsonb_build_object('status', 'closed');
    end if;
    return jsonb_build_object('status', 'agreed', 'name', c.guardian_name, 'email', c.guardian_email, 'manage', c.manage_token);
  end if;
  if not v_open or p_agree is null then
    update guardian_mails set helps = helps + 1 where request_id = m.request_id;
    if m.helps >= 3 then return jsonb_build_object('status', 'closed'); end if;
    return jsonb_build_object('status', case when v_open then 'unclear' else 'expired' end, 'name', m.guardian_name, 'email', m.guardian_email);
  end if;
  delete from guardian_mails where request_id = m.request_id;
  update guardian_requests set status = case when p_agree then 'agreed' else 'refused' end, answered_at = now(), mail_hint = null
  where id = m.request_id;
  if p_agree then
    insert into guardian_consents (request_id, guardian_name, guardian_email, version, reply_token, manage_token)
    values (m.request_id, m.guardian_name, m.guardian_email, m.version, m.reply_token, p_manage);
  end if;
  return jsonb_build_object('status', case when p_agree then 'agreed' else 'refused' end,
    'name', m.guardian_name, 'email', m.guardian_email, 'manage', p_manage);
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

-- 완료 메일의 링크에서 보는 동의 내용. 이름과 주소는 일부만 보여줘요.
create or replace function public.guardian_view(p_token text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('status', r.status, 'agreed_at', c.agreed_at, 'version', c.version,
    'name', left(c.guardian_name, 1) || repeat('*', char_length(c.guardian_name) - 1),
    'email', guardian_mask(c.guardian_email),
    'joined', r.child_user is not null)
  from guardian_consents c join guardian_requests r on r.id = c.request_id where c.manage_token = p_token;
$$;

-- 동의 취소. 보호자의 이름과 이메일을 바로 지우고, 지워야 할 자녀 계정을 돌려줘요.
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

-- 답이 없거나 쓰지 않은 부탁, 답을 기다리던 메일, 보낸 횟수 정리
create or replace function public.cleanup_guardian(p_now timestamptz default now()) returns void
language sql security definer set search_path = public as $$
  delete from guardian_requests where child_user is null
    and coalesce(answered_at, expires_at) < p_now - interval '30 days';
  delete from guardian_mails m using guardian_requests r where r.id = m.request_id and r.expires_at < p_now;
  update guardian_requests set mail_hint = null where mail_hint is not null and expires_at < p_now;
  delete from guardian_mail_log where at < p_now - interval '2 days';
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'guardian_ask(text, text, text)', 'guardian_ask_inviter(uuid, text, text)',
    'guardian_open(uuid, uuid)', 'guardian_refuse(uuid, uuid)', 'guardian_mail_start(uuid, uuid, text, text, text, text, text)',
    'guardian_mail_done(uuid, boolean)', 'guardian_mask(text)', 'guardian_reply(text, boolean, text)', 'guardian_claim(uuid, uuid, text)',
    'guardian_view(text)', 'guardian_cancel(text)', 'cleanup_guardian(timestamptz)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;

select cron.schedule('cleanup_guardian', '10 18 * * *', 'select public.cleanup_guardian()');
