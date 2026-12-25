-- 일본판. 이용자끼리 직접 쓴 글을 전해 주면 일본의 전기통신사업법에 따라 신고해야 할 수 있어서,
-- 일본어로 쓰는 사람과는 준비된 표현만 주고받아요. 보호자 동의는 부탁한 사람의 언어로 보여줘요.

alter table public.profiles add column lang text check (lang in ('ko', 'en', 'ja'));   -- 앱 언어. 기기를 등록할 때마다 맞춰요

create or replace function public.presets_only(p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from profiles where id = p_user and lang = 'ja');
$$;

-- 준비된 표현은 글 대신 번호로 저장하고, 앱과 웹이 보는 사람의 언어로 보여줘요. 예: preset:cheer.1
create or replace function public.is_preset(p_text text, p_kind text) returns boolean
language sql immutable set search_path = public as $$
  select p_text ~ ('^preset:' || p_kind || '\.[1-9][0-9]?$');
$$;

create or replace function public.check_cheer_text() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not is_preset(new.text, 'cheer') and (presets_only(new.from_user) or presets_only(new.to_user)) then
    raise exception 'PRESET_ONLY';
  end if;
  return new;
end;
$$;
create trigger cheers_text before insert on public.cheers for each row execute function check_cheer_text();

-- 초대든 링크든 참가자가 되는 순간에 확인해요.
create or replace function public.check_member_bet() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if presets_only(new.user_id) and exists (
    select 1 from challenges where id = new.challenge_id and bet is not null and not is_preset(bet, 'bet')
  ) then
    raise exception 'PRESET_ONLY';
  end if;
  return new;
end;
$$;
create trigger challenge_members_bet before insert on public.challenge_members for each row execute function check_member_bet();

create or replace function public.check_unlock_reason() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.reason is not null and exists (
    select 1 from challenge_members m where m.challenge_id = new.challenge_id and m.accept = 'accepted' and presets_only(m.user_id)
  ) then
    raise exception 'PRESET_ONLY';
  end if;
  return new;
end;
$$;
create trigger unlock_requests_reason before insert on public.unlock_requests for each row execute function check_unlock_reason();

-- 보호자 동의: 부탁한 사람의 언어로 메일과 페이지를 보여줘요.
alter table public.guardian_requests add column lang text not null default 'ko' check (lang in ('ko', 'ja'));

drop function public.guardian_ask(text, text, text);
create function public.guardian_ask(p_code text, p_secret_hash text, p_ip_hash text, p_lang text default 'ko') returns guardian_requests
language plpgsql security definer set search_path = public as $$
declare
  r guardian_requests;
begin
  if (select count(*) from guardian_requests where ip_hash = p_ip_hash and created_at > now() - interval '1 day') >= 30 then
    raise exception 'REQUEST_COOLDOWN';
  end if;
  insert into guardian_requests (code, secret_hash, ip_hash, lang) values (p_code, p_secret_hash, p_ip_hash, p_lang) returning * into r;
  return r;
end;
$$;

create or replace function public.guardian_view(p_token text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('status', r.status, 'lang', r.lang, 'agreed_at', c.agreed_at, 'version', c.version,
    'email', guardian_mask(c.guardian_email),
    'joined', r.child_user is not null)
  from guardian_consents c join guardian_requests r on r.id = c.request_id where c.token = p_token
  union all
  select jsonb_build_object('status', 'pending', 'lang', r.lang)
  from guardian_mails m join guardian_requests r on r.id = m.request_id
  where m.token = p_token and r.status = 'pending' and r.expires_at >= now();
$$;

do $$
declare
  f text;
begin
  foreach f in array array[
    'presets_only(uuid)', 'is_preset(text, text)', 'check_cheer_text()', 'check_member_bet()', 'check_unlock_reason()',
    'guardian_ask(text, text, text, text)', 'guardian_view(text)'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;
