-- 1분마다 push-dispatch를 불러 알림 대기열을 보내요. 개발 스펙 7.2, 8.3.
-- 비밀 값은 저장소나 사람 손을 거치지 않게 Vault 안에서 만들고, 함수도 Vault 값으로 확인해요.
create extension if not exists pg_net;

-- cron_secret: 처음 한 번만 임의로 만들어요.
do $$
begin
  if not exists (select 1 from vault.secrets where name = 'cron_secret') then
    perform vault.create_secret(encode(extensions.gen_random_bytes(32), 'hex'), 'cron_secret', 'push-dispatch 호출 확인용');
  end if;
end $$;

-- push-dispatch가 헤더 값을 확인할 때 써요. 값 자체는 밖으로 내보내지 않아요.
create or replace function public.cron_secret_valid(p_secret text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from vault.decrypted_secrets
    where name = 'cron_secret' and p_secret is not null and decrypted_secret = p_secret
  );
$$;
revoke all on function public.cron_secret_valid(text) from public, anon, authenticated;

-- 프로젝트 주소(project_url)는 원격 프로젝트에만 Vault로 넣어요. 없으면(로컬, CI) 아무것도 보내지 않아요.
select cron.schedule('push_dispatch', '* * * * *', $job$
  select net.http_post(
    url := u.decrypted_secret || '/functions/v1/push-dispatch',
    headers := jsonb_build_object(
      'content-type', 'application/json',
      'x-cron-secret', (select decrypted_secret from vault.decrypted_secrets where name = 'cron_secret')
    ),
    body := '{}'::jsonb
  )
  from vault.decrypted_secrets u
  where u.name = 'project_url'
$job$);
