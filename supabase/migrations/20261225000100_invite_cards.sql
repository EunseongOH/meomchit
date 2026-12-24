-- 초대 카드 이미지. 앱이 그린 미리보기(앱 이름이 들어간 카드)를 올려 두고,
-- 카카오톡과 다른 메신저가 링크 미리보기로 같은 이미지를 보여 줘요.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('invite-cards', 'invite-cards', true, 300000, array['image/jpeg'])
on conflict (id) do update set public = true, file_size_limit = 300000, allowed_mime_types = array['image/jpeg'];

alter table public.invites add column if not exists card_at timestamptz;

create or replace function public.invite_preview(p_code text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'kind', i.kind,
    'inviter_nickname', p.nickname,
    'challenge_id', i.challenge_id,
    'valid', i.canceled_at is null and i.expires_at > now() and p.deleted_at is null
      and (i.max_uses is null or i.used < i.max_uses)
      and (i.challenge_id is null or c.status = 'sent'),
    'app_label', m.app_label,
    'app_package', m.app_package,
    'days', c.days,
    'criterion', c.criterion,
    'bet', c.bet,
    'card', case when i.card_at is not null then 'invite-cards/' || i.code || '.jpg' end
  )
  from invites i
  join profiles p on p.id = i.inviter
  left join challenges c on c.id = i.challenge_id
  left join challenge_members m on m.challenge_id = c.id and m.user_id = c.creator
  where i.code = upper(p_code);
$$;
revoke all on function public.invite_preview(text) from public, anon, authenticated;
grant execute on function public.invite_preview(text) to service_role;
