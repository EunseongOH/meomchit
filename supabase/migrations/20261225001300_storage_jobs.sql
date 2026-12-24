-- 상대 꺼짐 알림 바로잡기, 내 정보 파일 만들기, 탈퇴 30일 뒤 완전 삭제. 개발 스펙 7.2, 8.2, 8.6.

-- 1. 살아 있음 신호 ------------------------------------------------------------

-- 하루 횟수를 올린 기기는 켜져 있는 거라 신호로도 쳐요.
create or replace function public.day_count(
  p_user uuid, p_id uuid, p_day date, p_opens int, p_gap int, p_device uuid
) returns void
language plpgsql security definer set search_path = public as $$
declare
  m challenge_members;
  c challenges;
begin
  if (select record_device_id from profiles where id = p_user) is distinct from p_device then
    raise exception 'NOT_RECORD_DEVICE';
  end if;
  update devices set last_seen_at = now() where id = p_device and user_id = p_user;
  select * into c from challenges where id = p_id;
  select * into m from challenge_members where challenge_id = p_id and user_id = p_user and accept = 'accepted';
  if c.id is null or m.user_id is null or c.status <> 'active' or m.first_day is null
     or p_day < m.first_day or p_day > m.first_day + (c.days - 1) then
    raise exception 'DAY_OUT_OF_RANGE';
  end if;
  insert into challenge_days (challenge_id, user_id, day_key, opens, gap_minutes, updated_at)
  values (p_id, p_user, p_day, greatest(p_opens, 0), greatest(coalesce(p_gap, 0), 0), now())
  on conflict (challenge_id, user_id, day_key) do update
    set opens = excluded.opens, gap_minutes = excluded.gap_minutes, updated_at = now();
end;
$$;

-- 이 사람의 멈칫이 꺼져 있는지. 접근성이 꺼졌으면 바로, 신호가 없으면 2시간 뒤에 꺼진 것으로 봐요.
-- 밤 10시부터 아침 8시(그 사람 시간대)에는 휴대폰이 잠들어 신호가 늦을 수 있어서 조용한 시간으로 세지 않아요.
create or replace function public.is_device_silent(p_user uuid, p_now timestamptz default now()) returns boolean
language sql stable security definer set search_path = public as $$
  select d.id is null
    or d.accessibility_on is false
    or (extract(hour from p_now at time zone p.tz) between 8 and 21
        and greatest(coalesce(d.last_seen_at, '-infinity'), ((p_now at time zone p.tz)::date + time '08:00') at time zone p.tz)
            < p_now - interval '2 hours')
  from profiles p left join devices d on d.id = p.record_device_id
  where p.id = p_user;
$$;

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

-- 아침 8시로 미뤄 둔 꺼짐 알림은, 보낼 때 이미 다시 켜졌으면 보내지 않아요. 나머지는 이전과 같아요.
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

  delete from notify_queue q
  where q.type = 'opponent_off' and q.sent_at is null and q.send_after <= p_now
    and is_device_silent((q.payload ->> 'actor_id')::uuid, p_now) is not true;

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

-- 2. 내 정보 내려받기 ----------------------------------------------------------
-- 상태: queued(기다림) > working(만드는 중) > ready(받을 수 있음) > expired(7일 지남). 다섯 번 실패하면 failed.

alter table public.export_requests
  add column claimed_at timestamptz,
  add column attempts int not null default 0;

-- 만들 요청을 꺼내요. 만들다 멈춘 요청은 10분 뒤에 다시 꺼내요.
create or replace function public.export_claim(p_limit int default 3, p_now timestamptz default now())
returns table (id uuid, user_id uuid)
language plpgsql security definer set search_path = public as $$
begin
  update export_requests e set status = 'failed'
  where e.status = 'working' and e.attempts >= 5 and e.claimed_at < p_now - interval '10 minutes';
  return query
  with picked as (
    select e.id from export_requests e join profiles p on p.id = e.user_id and p.deleted_at is null
    where e.status = 'queued' or (e.status = 'working' and e.claimed_at < p_now - interval '10 minutes')
    order by e.created_at limit p_limit for update of e skip locked
  )
  update export_requests e set status = 'working', claimed_at = p_now, attempts = e.attempts + 1
  from picked where e.id = picked.id
  returning e.id, e.user_id;
end;
$$;

create or replace function public.export_finish(p_id uuid, p_path text, p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_user uuid;
begin
  update export_requests set status = 'ready', object_path = p_path, ready_at = p_now, expires_at = p_now + interval '7 days'
  where id = p_id and status = 'working' returning user_id into v_user;
  if found then
    insert into notify_queue (user_id, type, payload) values (v_user, 'export_ready', '{}');
  end if;
end;
$$;

-- 서버에 있는 내 정보. 다른 사람 것은 앱에서 이미 보이는 닉네임만 담고, 알림 토큰과 구매 토큰은 담지 않아요.
create or replace function public.export_data(p_user uuid) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'account', (select jsonb_build_object('id', p.id, 'nickname', p.nickname, 'email', u.email, 'created_at', p.created_at,
        'login', (select jsonb_agg(distinct x.provider) from (
            select i.provider::text as provider from auth.identities i where i.user_id = p.id
            union all select 'naver' from naver_identities n where n.user_id = p.id) x),
        'day_start_min', p.day_start_min, 'tz', p.tz, 'visibility', p.visibility)
      from profiles p join auth.users u on u.id = p.id where p.id = p_user),
    'consents', (select coalesce(jsonb_agg(jsonb_build_object('item', c.item, 'version', c.version, 'agreed', c.agreed, 'at', c.at) order by c.at), '[]')
      from consents c where c.user_id = p_user),
    'devices', (select coalesce(jsonb_agg(jsonb_build_object('platform', d.platform, 'app_version', d.app_version,
        'accessibility_on', d.accessibility_on, 'last_seen_at', d.last_seen_at, 'created_at', d.created_at) order by d.created_at), '[]')
      from devices d where d.user_id = p_user),
    'friends', (select coalesce(jsonb_agg(jsonb_build_object('nickname', p.nickname, 'since', f.created_at) order by f.created_at), '[]')
      from friendships f join profiles p on p.id = case when f.user_a = p_user then f.user_b else f.user_a end
      where p_user in (f.user_a, f.user_b)),
    'blocks', (select coalesce(jsonb_agg(jsonb_build_object('nickname', p.nickname, 'at', b.created_at) order by b.created_at), '[]')
      from blocks b join profiles p on p.id = b.blocked where b.blocker = p_user),
    'invites', (select coalesce(jsonb_agg(jsonb_build_object('kind', i.kind, 'used', i.used, 'created_at', i.created_at, 'expires_at', i.expires_at)
        order by i.created_at), '[]') from invites i where i.inviter = p_user),
    'challenges', (select coalesce(jsonb_agg(jsonb_build_object(
        'kind', c.kind, 'days', c.days, 'criterion', c.criterion, 'bet', c.bet, 'status', c.status, 'created_by_me', c.creator = p_user,
        'starts_at', c.starts_at, 'ends_at', c.ends_at, 'created_at', c.created_at,
        'app', m.app_package, 'app_label', m.app_label, 'daily_goal', m.daily_goal, 'accept', m.accept,
        'forfeited_at', m.forfeited_at, 'rank', m.rank,
        'with', (select coalesce(jsonb_agg(p.nickname), '[]') from challenge_members o join profiles p on p.id = o.user_id
                 where o.challenge_id = c.id and o.user_id <> p_user),
        'my_days', (select coalesce(jsonb_agg(jsonb_build_object('day', d.day_key, 'opens', d.opens) order by d.day_key), '[]')
                    from challenge_days d where d.challenge_id = c.id and d.user_id = p_user)
      ) order by c.created_at), '[]')
      from challenge_members m join challenges c on c.id = m.challenge_id where m.user_id = p_user),
    'unlock_requests', (select coalesce(jsonb_agg(jsonb_build_object('app', r.app_package, 'kind', r.kind, 'duration', r.duration,
        'reason', r.reason, 'status', r.status, 'created_at', r.created_at) order by r.created_at), '[]')
      from unlock_requests r where r.requester = p_user),
    'unlock_votes', (select coalesce(jsonb_agg(jsonb_build_object('approve', v.approve, 'at', v.at) order by v.at), '[]')
      from unlock_votes v where v.voter = p_user),
    'cheers_sent', (select coalesce(jsonb_agg(jsonb_build_object('to', p.nickname, 'text', c.text, 'at', c.created_at) order by c.created_at), '[]')
      from cheers c join profiles p on p.id = c.to_user where c.from_user = p_user),
    'cheers_received', (select coalesce(jsonb_agg(jsonb_build_object('from', p.nickname, 'text', c.text, 'at', c.created_at) order by c.created_at), '[]')
      from cheers c join profiles p on p.id = c.from_user where c.to_user = p_user and not is_blocked(c.from_user, c.to_user)),
    'reports', (select coalesce(jsonb_agg(jsonb_build_object('reason', r.reason, 'at', r.at) order by r.at), '[]')
      from reports r where r.reporter = p_user),
    'subscriptions', (select coalesce(jsonb_agg(jsonb_build_object('store', s.store, 'product_id', s.product_id, 'status', s.status,
        'expires_at', s.expires_at) order by s.updated_at), '[]') from subscriptions s where s.user_id = p_user)
  );
$$;

-- 3. 탈퇴 30일 뒤 완전 삭제 ----------------------------------------------------
-- 지난 도전 결과는 상대에게 "알 수 없음"으로 남아야 해요(기능 명세 10장). 이 연결이 있으면 도전을 한 번이라도 한 계정은
-- 지워지지 않아서 풀어요. 프로필이 지워지면 남은 id로는 누구인지 알 수 없어요.
alter table public.challenges drop constraint challenges_creator_fkey;
alter table public.challenge_members drop constraint challenge_members_user_id_fkey;
alter table public.challenge_days drop constraint challenge_days_user_id_fkey;
alter table public.unlock_requests drop constraint unlock_requests_requester_fkey;
alter table public.unlock_votes drop constraint unlock_votes_voter_fkey;

create or replace function public.accounts_to_purge(p_now timestamptz default now()) returns setof uuid
language sql stable security definer set search_path = public as $$
  select id from profiles where deleted_at < p_now - interval '30 days' order by deleted_at;
$$;

-- 계정 하나를 완전히 지워요. storage-jobs가 백업과 내 정보 파일을 먼저 지운 뒤에 불러요.
create or replace function public.purge_account(p_user uuid, p_now timestamptz default now()) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  perform 1 from profiles where id = p_user and deleted_at < p_now - interval '30 days' for update;
  if not found then return false; end if;
  update unlock_requests set reason = null where requester = p_user;
  delete from processed_requests where user_id = p_user;
  delete from auth.users where id = p_user;
  -- 참가자가 모두 지워진 도전은 볼 사람이 없어서 함께 지워요.
  delete from challenges c
  where exists (select 1 from challenge_members m where m.challenge_id = c.id and m.user_id = p_user)
    and not exists (select 1 from challenge_members m join profiles p on p.id = m.user_id where m.challenge_id = c.id);
  return true;
end;
$$;

create or replace function public.cleanup_processed_requests() returns void
language sql security definer set search_path = public as $$
  delete from processed_requests where at < now() - interval '30 days';
$$;

-- 파일은 두고 계정만 지우던 예전 정리 작업은 없애요.
select cron.unschedule(jobid) from cron.job where jobname = 'cleanup_deleted_accounts';
drop function public.cleanup_deleted_accounts();

do $$
declare
  f text;
begin
  foreach f in array array[
    'day_count(uuid, uuid, date, int, int, uuid)', 'is_device_silent(uuid, timestamptz)', 'detect_silent_devices(timestamptz)',
    'notify_claim(int, timestamptz)', 'export_claim(int, timestamptz)', 'export_finish(uuid, text, timestamptz)', 'export_data(uuid)',
    'accounts_to_purge(timestamptz)', 'purge_account(uuid, timestamptz)', 'cleanup_processed_requests()'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end;
$$;

-- 4. 예약 ----------------------------------------------------------------------
-- push_dispatch와 같은 방식으로 Vault의 주소와 비밀 값을 써요. project_url이 없으면(로컬, CI) 부르지 않아요.
create or replace function public.call_storage_jobs(p_job text) returns void
language sql security definer set search_path = '' as $$
  select net.http_post(
    url := u.decrypted_secret || '/functions/v1/storage-jobs',
    headers := jsonb_build_object(
      'content-type', 'application/json',
      'x-cron-secret', (select decrypted_secret from vault.decrypted_secrets where name = 'cron_secret')
    ),
    body := jsonb_build_object('job', p_job),
    timeout_milliseconds := 60000
  )
  from vault.decrypted_secrets u
  where u.name = 'project_url';
$$;
revoke all on function public.call_storage_jobs(text) from public, anon, authenticated;

-- 만들 요청이 있을 때만 1분마다 불러요.
select cron.schedule('build_exports', '* * * * *', $job$
  select public.call_storage_jobs('exports')
  where exists (select 1 from public.export_requests
                where status = 'queued' or (status = 'working' and claimed_at < now() - interval '10 minutes'))
$job$);
-- 매일 새벽 3시(서울): 7일 지난 내 정보 파일, 30일 지난 요청 기록, 탈퇴 30일 지난 계정과 파일
select cron.schedule('storage_cleanup', '0 18 * * *', $job$ select public.call_storage_jobs('cleanup') $job$);
