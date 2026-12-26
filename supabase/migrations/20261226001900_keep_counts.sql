-- 도전 기록이 줄어들지 않게 하기, 잘못된 시간대 한 건이 모두의 예약 작업을 멈추지 않게 하기. 개발 스펙 7.2, 8.2.

-- 1. 하루 횟수 -----------------------------------------------------------------

-- 연 횟수는 하루 안에서 늘기만 해요. 기록을 초기화하거나 휴대폰을 바꾸면 기기에 남은 기록이 적어지는데,
-- 그 값이 이미 올라온 횟수를 덮어써서 도전 결과가 바뀌지 않게 큰 값을 남겨요.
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
    set opens = greatest(challenge_days.opens, excluded.opens),
        gap_minutes = greatest(challenge_days.gap_minutes, excluded.gap_minutes), updated_at = now();
end;
$$;

-- 2. 시간대 --------------------------------------------------------------------

create or replace function public.is_valid_tz(p_tz text) returns boolean
language plpgsql stable set search_path = public as $$
begin
  perform now() at time zone p_tz;
  return p_tz is not null;
exception when others then
  return false;
end;
$$;

-- 알림과 꺼짐 확인은 여러 사람을 한 번에 계산해서, 모르는 시간대가 하나만 있어도 전부 실패해요. 저장할 때 막아요.
create or replace function public.keep_valid_tz() returns trigger
language plpgsql set search_path = public as $$
begin
  if not is_valid_tz(new.tz) then
    new.tz := case when tg_op = 'UPDATE' and is_valid_tz(old.tz) then old.tz else 'Asia/Seoul' end;
  end if;
  return new;
end;
$$;

create trigger profiles_valid_tz before insert or update of tz on public.profiles
  for each row execute function public.keep_valid_tz();

update public.profiles set tz = 'Asia/Seoul' where not is_valid_tz(tz);
