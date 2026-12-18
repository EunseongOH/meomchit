-- 멈칫 핵심 테이블. 개발 스펙 6장 기준.
-- 앱은 읽기만 하고 쓰기는 Edge Function(service role)이 해요. 예외는 profiles의 설정 몇 개예요.

create extension if not exists pgcrypto;

create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  nickname text unique check (char_length(nickname) between 2 and 10),
  day_start_min int not null default 240 check (day_start_min between 0 and 1439),
  tz text not null default 'Asia/Seoul',
  visibility text not null default 'challenge_only'
    check (visibility in ('challenge_only', 'all_apps', 'hidden')),
  plan text not null default 'free',          -- 화면 표시용 사본. 권한 판단은 my_entitlements()
  plus_until timestamptz,
  record_device_id uuid,
  deleted_at timestamptz,
  created_at timestamptz not null default now()
);

create table public.consents (
  user_id uuid not null references public.profiles (id) on delete cascade,
  item text not null,                          -- age14, terms, privacy, marketing
  version text not null,
  agreed boolean not null,
  at timestamptz not null default now(),
  primary key (user_id, item, version)
);

create table public.devices (
  id uuid primary key,
  user_id uuid not null references public.profiles (id) on delete cascade,
  fcm_token text,
  platform text not null default 'android',
  app_version text,
  accessibility_on boolean,
  last_seen_at timestamptz,
  created_at timestamptz not null default now()
);

create table public.friendships (
  user_a uuid not null references public.profiles (id) on delete cascade,
  user_b uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_a, user_b),
  check (user_a < user_b)
);

create table public.blocks (
  blocker uuid not null references public.profiles (id) on delete cascade,
  blocked uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (blocker, blocked)
);

create table public.challenges (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('duel', 'group')),
  creator uuid not null references public.profiles (id),
  days int not null check (days in (3, 7, 14)),
  criterion text not null check (criterion in ('fewer_opens', 'goal_days', 'most_reduced')),
  bet text check (char_length(bet) <= 30),
  status text not null default 'sent'
    check (status in ('sent', 'waiting', 'active', 'finished', 'canceled', 'void')),
  via_link boolean not null default false,
  starts_at timestamptz,
  ends_at timestamptz,
  result_ready_at timestamptz,
  created_at timestamptz not null default now()
);

create table public.challenge_members (
  challenge_id uuid not null references public.challenges (id) on delete cascade,
  user_id uuid not null references public.profiles (id),
  app_package text,
  app_label text,
  daily_goal int,
  day_start_min int,
  tz text,
  accept text not null default 'pending' check (accept in ('pending', 'accepted', 'declined')),
  forfeited_at timestamptz,
  rank int,
  primary key (challenge_id, user_id)
);

create table public.challenge_days (
  challenge_id uuid not null references public.challenges (id) on delete cascade,
  user_id uuid not null references public.profiles (id),
  day_key date not null,
  opens int not null check (opens >= 0),
  gap_minutes int not null default 0,
  updated_at timestamptz not null default now(),
  primary key (challenge_id, user_id, day_key)
);

create table public.invites (
  code text primary key,
  kind text not null check (kind in ('friend', 'challenge')),
  inviter uuid not null references public.profiles (id) on delete cascade,
  challenge_id uuid references public.challenges (id) on delete cascade,
  max_uses int,                                 -- null = 여러 번
  used int not null default 0,
  expires_at timestamptz not null,
  canceled_at timestamptz,
  created_at timestamptz not null default now()
);

create table public.unlock_requests (
  id uuid primary key,
  challenge_id uuid not null references public.challenges (id) on delete cascade,
  requester uuid not null references public.profiles (id),
  app_package text not null,
  kind text not null check (kind in ('unlock', 'pause', 'loosen')),
  duration text not null check (duration in ('1h', 'today', 'until_end')),
  reason text check (char_length(reason) <= 40),
  status text not null default 'pending'
    check (status in ('pending', 'approved', 'denied', 'expired', 'canceled')),
  grant_until timestamptz,
  expires_at timestamptz not null,
  created_at timestamptz not null default now()
);

create table public.unlock_votes (
  request_id uuid not null references public.unlock_requests (id) on delete cascade,
  voter uuid not null references public.profiles (id),
  approve boolean not null,
  at timestamptz not null default now(),
  primary key (request_id, voter)
);

create table public.cheers (
  id uuid primary key,
  from_user uuid not null references public.profiles (id) on delete cascade,
  to_user uuid not null references public.profiles (id) on delete cascade,
  challenge_id uuid references public.challenges (id) on delete set null,
  text text not null check (char_length(text) <= 100),
  day_key date not null,
  created_at timestamptz not null default now(),
  unique (from_user, to_user, day_key)
);

create table public.reports (
  id uuid primary key default gen_random_uuid(),
  reporter uuid not null references public.profiles (id) on delete cascade,
  target_user uuid references public.profiles (id) on delete set null,
  cheer_id uuid references public.cheers (id) on delete set null,
  reason text,
  at timestamptz not null default now()
);

create table public.subscriptions (
  user_id uuid not null references public.profiles (id) on delete cascade,
  store text not null default 'google_play',
  product_id text not null,
  purchase_token text primary key,
  status text not null,                         -- active, grace, on_hold, canceled, expired
  expires_at timestamptz,
  updated_at timestamptz not null default now()
);

create table public.backups (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  object_path text not null,
  size_bytes int,
  days int,
  apps int,
  created_at timestamptz not null default now()
);

create table public.export_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  status text not null default 'queued',
  object_path text,
  ready_at timestamptz,
  expires_at timestamptz,
  created_at timestamptz not null default now()
);

-- 같은 요청 id를 두 번 처리하지 않게 저장해 둬요.
create table public.processed_requests (
  request_id uuid primary key,
  user_id uuid,
  fn text not null,
  response jsonb,
  at timestamptz not null default now()
);

-- 예약 작업과 함수가 채우고 push-dispatch가 보내는 푸시 큐.
create table public.notify_queue (
  id bigserial primary key,
  user_id uuid not null references public.profiles (id) on delete cascade,
  type text not null,
  payload jsonb not null default '{}',
  send_after timestamptz not null default now(),
  sent_at timestamptz,
  created_at timestamptz not null default now()
);

create index on public.challenge_members (user_id);
create index on public.unlock_requests (status, expires_at);
create index on public.challenges (status, starts_at);
create index on public.notify_queue (sent_at, send_after);
create index on public.devices (user_id);
