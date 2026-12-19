-- 초대 미리 보기에 도전 내용을 더해요(개발 스펙 8.5: 닉네임, 앱 이름, 기간, 내기만).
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
    'bet', c.bet
  )
  from invites i
  join profiles p on p.id = i.inviter
  left join challenges c on c.id = i.challenge_id
  left join challenge_members m on m.challenge_id = c.id and m.user_id = c.creator
  where i.code = upper(p_code);
$$;
revoke all on function public.invite_preview(text) from public, anon, authenticated;
grant execute on function public.invite_preview(text) to service_role;
