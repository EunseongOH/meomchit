-- 예약 작업 등록(개발 스펙 7.2). pg_cron을 켜고 이름으로 등록해요(같은 이름이면 덮어써요).
-- 1분마다 푸시 보내기(push-dispatch)는 비밀 값이 들어가서 docs/setup.md대로 대시보드에서 따로 등록해요.
create extension if not exists pg_cron;

select cron.schedule('start_challenges', '*/5 * * * *', 'select public.start_challenges()');
select cron.schedule('finish_challenges', '*/15 * * * *', 'select public.finish_challenges()');
select cron.schedule('expire_challenge_invites', '*/5 * * * *', 'select public.expire_challenge_invites()');
select cron.schedule('expire_unlock_requests', '* * * * *', 'select public.expire_unlock_requests()');
select cron.schedule('detect_silent_devices', '*/15 * * * *', 'select public.detect_silent_devices()');
select cron.schedule('trial_ending', '0 0 * * *', 'select public.trial_ending()');
select cron.schedule('cleanup_deleted_accounts', '0 18 * * *', 'select public.cleanup_deleted_accounts()');
