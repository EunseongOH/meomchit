-- 읽기 권한(RLS). 개발 스펙 6.2 기준.
-- 쓰기 정책은 profiles의 설정 세 개만 열고, 나머지는 service role(Edge Function)만 써요.

-- 두 사람 사이에 어느 쪽이든 차단이 있으면 true
create or replace function public.is_blocked(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from blocks
                 where (blocker = a and blocked = b) or (blocker = b and blocked = a));
$$;

create or replace function public.is_friend(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from friendships
                 where user_a = least(a, b) and user_b = greatest(a, b));
$$;

create or replace function public.in_challenge(p_challenge uuid, p_user uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from challenge_members
                 where challenge_id = p_challenge and user_id = p_user);
$$;

-- 같은 도전에 있는 사이인지
create or replace function public.shares_challenge(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from challenge_members m1
                 join challenge_members m2 on m1.challenge_id = m2.challenge_id
                 where m1.user_id = a and m2.user_id = b);
$$;

alter table public.profiles enable row level security;
alter table public.consents enable row level security;
alter table public.devices enable row level security;
alter table public.friendships enable row level security;
alter table public.blocks enable row level security;
alter table public.challenges enable row level security;
alter table public.challenge_members enable row level security;
alter table public.challenge_days enable row level security;
alter table public.invites enable row level security;
alter table public.unlock_requests enable row level security;
alter table public.unlock_votes enable row level security;
alter table public.cheers enable row level security;
alter table public.reports enable row level security;
alter table public.subscriptions enable row level security;
alter table public.backups enable row level security;
alter table public.export_requests enable row level security;
alter table public.processed_requests enable row level security;
alter table public.notify_queue enable row level security;
alter table public.features enable row level security;
alter table public.plans enable row level security;
alter table public.plan_features enable row level security;
alter table public.products enable row level security;
alter table public.user_overrides enable row level security;
alter table public.config_meta enable row level security;

-- profiles: 내 줄은 전부 읽고, 설정 세 개만 고쳐요. 다른 사람은 public_profiles 뷰로 봐요.
create policy profiles_self_read on public.profiles for select to authenticated
  using (id = auth.uid());
create policy profiles_self_update on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());
revoke update on public.profiles from authenticated;
grant update (day_start_min, tz, visibility) on public.profiles to authenticated;

-- 친구이거나 같은 도전에 있고 차단 관계가 아닌 사람의 id와 닉네임만
create view public.public_profiles with (security_barrier = true) as
  select p.id,
         case when p.deleted_at is null then p.nickname else null end as nickname
  from public.profiles p
  where p.id = auth.uid()
     or ((public.is_friend(auth.uid(), p.id) or public.shares_challenge(auth.uid(), p.id))
         and not public.is_blocked(auth.uid(), p.id));
grant select on public.public_profiles to authenticated;

create policy devices_self on public.devices for select to authenticated
  using (user_id = auth.uid());

create policy friendships_mine on public.friendships for select to authenticated
  using (auth.uid() in (user_a, user_b));

create policy blocks_mine on public.blocks for select to authenticated
  using (blocker = auth.uid());

create policy challenges_member on public.challenges for select to authenticated
  using (public.in_challenge(id, auth.uid()));
create policy challenge_members_member on public.challenge_members for select to authenticated
  using (public.in_challenge(challenge_id, auth.uid()));
create policy challenge_days_member on public.challenge_days for select to authenticated
  using (public.in_challenge(challenge_id, auth.uid()));

create policy invites_mine on public.invites for select to authenticated
  using (inviter = auth.uid());

create policy unlock_requests_member on public.unlock_requests for select to authenticated
  using (public.in_challenge(challenge_id, auth.uid()));
create policy unlock_votes_member on public.unlock_votes for select to authenticated
  using (exists (select 1 from public.unlock_requests r
                 where r.id = request_id and public.in_challenge(r.challenge_id, auth.uid())));

create policy cheers_mine on public.cheers for select to authenticated
  using ((from_user = auth.uid() or to_user = auth.uid())
         and not public.is_blocked(from_user, to_user));

create policy subscriptions_mine on public.subscriptions for select to authenticated
  using (user_id = auth.uid());
create policy backups_mine on public.backups for select to authenticated
  using (user_id = auth.uid());
create policy export_requests_mine on public.export_requests for select to authenticated
  using (user_id = auth.uid());

-- 요금제 설정은 누구나 읽어도 돼요(멈칫 플러스 안내 화면, 로그인 전 기본값).
create policy features_read on public.features for select to anon, authenticated using (true);
create policy plans_read on public.plans for select to anon, authenticated using (active);
create policy plan_features_read on public.plan_features for select to anon, authenticated using (true);
create policy products_read on public.products for select to anon, authenticated using (active);
create policy config_meta_read on public.config_meta for select to anon, authenticated using (true);
create policy user_overrides_mine on public.user_overrides for select to authenticated
  using (user_id = auth.uid());

-- consents, reports, processed_requests, notify_queue: 정책 없음 = 앱에서 읽고 쓸 수 없음
