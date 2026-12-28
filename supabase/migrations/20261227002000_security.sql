-- 보안 강화. 앱이 직접 읽고 쓸 수 있는 범위를 꼭 필요한 만큼만 남기고, 같은 사람이나 같은 곳에서 오는 많은 요청을 막아요.

-- 1. 읽기 권한 확인 함수 -------------------------------------------------------
-- public에 있던 is_blocked, is_friend 같은 함수는 누구나 /rest/v1/rpc로 불러서 남의 관계(차단했는지, 친구인지, 요금제)를
-- 물어볼 수 있었어요. API로 열리지 않는 private에 "나"를 기준으로만 답하는 함수를 두고, 정책은 이것만 써요.
create schema if not exists private;
revoke all on schema private from public;
grant usage on schema private to authenticated, service_role;

-- 내가 있는 도전인지. 초대를 받고 아직 답하지 않은 도전도 내용은 볼 수 있어요.
create function private.in_challenge(p_challenge uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.challenge_members m
                 where m.challenge_id = p_challenge and m.user_id = (select auth.uid()));
$$;

-- 내가 참여한 도전인지. 거절했거나 아직 답하지 않은 사람은 다른 사람의 하루 횟수와 허락 요청을 볼 수 없어요.
create function private.joined_challenge(p_challenge uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.challenge_members m
                 where m.challenge_id = p_challenge and m.user_id = (select auth.uid()) and m.accept = 'accepted');
$$;

-- 나와 이 사람 사이에 어느 쪽이든 차단이 있는지
create function private.blocked_with(p_other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select public.is_blocked((select auth.uid()), p_other);
$$;

-- 닉네임을 볼 수 있는 사람인지: 나, 친구, 같은 도전에 있는 사람(차단 관계가 아닐 때)
create function private.can_see(p_other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select p_other = (select auth.uid())
    or ((public.is_friend((select auth.uid()), p_other) or public.shares_challenge((select auth.uid()), p_other))
        and not public.is_blocked((select auth.uid()), p_other));
$$;

revoke all on all functions in schema private from public;
grant execute on all functions in schema private to authenticated, service_role;

alter policy challenges_member on public.challenges using (private.in_challenge(id));
alter policy challenge_members_member on public.challenge_members using (private.in_challenge(challenge_id));
alter policy challenge_days_member on public.challenge_days using (private.joined_challenge(challenge_id));
alter policy unlock_requests_member on public.unlock_requests using (private.joined_challenge(challenge_id));
alter policy unlock_votes_member on public.unlock_votes
  using (exists (select 1 from public.unlock_requests r where r.id = request_id and private.joined_challenge(r.challenge_id)));
alter policy cheers_mine on public.cheers
  using ((select auth.uid()) in (from_user, to_user)
         and not private.blocked_with(case when from_user = (select auth.uid()) then to_user else from_user end));

create or replace view public.public_profiles with (security_barrier = true) as
  select p.id, case when p.deleted_at is null then p.nickname else null end as nickname
  from public.profiles p
  where private.can_see(p.id);

-- 2. 표와 함수 권한 ------------------------------------------------------------
-- 쓰기는 Edge Function만 해요. RLS가 막고 있지만, 정책을 하나 잘못 쓰더라도 뚫리지 않게 권한도 거둬요.
drop policy profiles_self_update on public.profiles;
revoke insert, update, delete, truncate, references, trigger on all tables in schema public from anon, authenticated;
revoke all on all sequences in schema public from anon, authenticated;

-- 로그인 전에는 요금제 안내에 쓰는 표만 읽어요.
revoke select on all tables in schema public from anon;
grant select on public.features, public.plans, public.plan_features, public.products, public.config_meta to anon;

-- 서버만 쓰는 표
revoke all on public.consents, public.reports, public.processed_requests, public.notify_queue, public.naver_identities from authenticated;

do $$
declare
  f text;
begin
  foreach f in array array[
    'current_plan(uuid)', 'is_blocked(uuid, uuid)', 'is_friend(uuid, uuid)', 'in_challenge(uuid, uuid)', 'shares_challenge(uuid, uuid)',
    'new_invite_code()', 'votes_needed(int)', 'bump_config_version()', 'is_valid_tz(text)', 'keep_valid_tz()'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;
revoke all on function public.my_entitlements() from public, anon;
grant execute on function public.my_entitlements() to authenticated;

alter function public.bump_config_version() set search_path = public;
alter function public.votes_needed(int) set search_path = public;

-- 앞으로 만드는 표와 함수는 자동으로 열리지 않아요. 앱이 읽어야 하면 마이그레이션에 grant를 직접 적어요.
alter default privileges for role postgres in schema public revoke all on tables from anon, authenticated;
alter default privileges for role postgres in schema public revoke all on sequences from anon, authenticated;
alter default privileges for role postgres in schema public revoke execute on functions from anon, authenticated;

-- 3. 초대 코드 -----------------------------------------------------------------
-- random()은 앞뒤 값을 짐작할 수 있어서 암호용 난수로 바꿔요. 글자 31개가 고르게 나오도록 248 이상은 버려요.
create or replace function public.new_invite_code() returns text
language plpgsql volatile set search_path = public as $$
declare
  alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  v_code text;
  v_byte int;
begin
  loop
    v_code := '';
    while length(v_code) < 8 loop
      v_byte := get_byte(extensions.gen_random_bytes(1), 0);
      continue when v_byte >= 248;
      v_code := v_code || substr(alphabet, 1 + v_byte % 31, 1);
    end loop;
    exit when not exists (select 1 from invites where invites.code = v_code);
  end loop;
  return v_code;
end;
$$;

-- 4. 요청 횟수 제한 --------------------------------------------------------------
create table private.rate_limits (
  key text not null,                -- 함수 이름과 사용자 id, 또는 되돌릴 수 없게 바꾼 접속 주소
  window_start timestamptz not null,
  hits int not null default 1,
  primary key (key, window_start)
);
create index on private.rate_limits (window_start);
alter table private.rate_limits enable row level security;

-- 이번 시간 칸에서 p_max번을 넘지 않았으면 true
create function public.rate_hit(p_key text, p_max int, p_window_sec int) returns boolean
language plpgsql security definer set search_path = '' as $$
declare
  v_hits int;
begin
  insert into private.rate_limits as r (key, window_start)
  values (p_key, to_timestamp(floor(extract(epoch from now()) / p_window_sec) * p_window_sec))
  on conflict (key, window_start) do update set hits = r.hits + 1
  returning r.hits into v_hits;
  return v_hits <= p_max;
end;
$$;
revoke all on function public.rate_hit(text, int, int) from public, anon, authenticated;
grant execute on function public.rate_hit(text, int, int) to service_role;

select cron.schedule('cleanup_rate_limits', '20 * * * *', $job$ delete from private.rate_limits where window_start < now() - interval '1 day' $job$);

-- 보호자 동의 메일: 한 곳에서 부탁을 여러 개 만들어 모르는 사람에게 메일을 보내거나 하루 발송량을 다 쓰지 못하게 해요.
create or replace function public.guardian_mail_start(
  p_id uuid, p_by uuid, p_email text, p_hash text, p_version text, p_token text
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
  if (select count(*) from guardian_mail_log l join guardian_requests q on q.id = l.request_id
      where q.ip_hash = r.ip_hash and l.at > now() - interval '1 day') >= 20 then
    raise exception 'MAIL_BUSY';
  end if;
  insert into guardian_mail_log (email_hash, request_id) values (p_hash, p_id);
  insert into guardian_mails as g (request_id, guardian_email, version, token)
  values (p_id, p_email, p_version, p_token)
  on conflict (request_id) do update set guardian_email = excluded.guardian_email,
    version = excluded.version,
    token = case when g.guardian_email = excluded.guardian_email and g.version = excluded.version then g.token else excluded.token end
  returning * into m;
  return jsonb_build_object('token', m.token, 'expires_at', r.expires_at);
end;
$$;

-- 5. 파일 크기 -----------------------------------------------------------------
-- 올리기 주소를 받은 사람이 큰 파일로 저장 공간을 채우지 못하게 해요.
update storage.buckets set file_size_limit = 20 * 1024 * 1024 where id = 'backups';
update storage.buckets set file_size_limit = 40 * 1024 * 1024 where id = 'exports';
