-- 앱(anon, authenticated)이 직접 닿을 수 있는 범위를 지켜요.
-- 새 표나 함수를 만들 때 이 테스트가 깨지면, 정말 앱이 직접 써야 하는지 먼저 확인해요.
create extension if not exists pgtap with schema extensions;
begin;
select plan(24);

create function pg_temp.u(n text) returns uuid language sql immutable as $$ select ('00000000-0000-0000-0000-00000000000' || n)::uuid $$;
create function pg_temp.login(n text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', pg_temp.u(n), 'role', 'authenticated')::text, true) $$;

-- 권한
select is_empty($$ select c.relname from pg_class c where c.relnamespace = 'public'::regnamespace and c.relkind = 'r' and not c.relrowsecurity $$,
  '모든 표에 RLS가 켜져 있어요');
select is_empty($$
  select c.relname, r.role, p.priv
  from pg_class c, unnest(array['anon', 'authenticated']) as r(role), unnest(array['INSERT', 'UPDATE', 'DELETE', 'TRUNCATE']) as p(priv)
  where c.relnamespace = 'public'::regnamespace and c.relkind in ('r', 'v') and has_table_privilege(r.role, c.oid, p.priv) $$,
  '앱은 표에 직접 쓸 수 없어요');
select is_empty($$
  select a.attrelid::regclass, a.attname from pg_attribute a join pg_class c on c.oid = a.attrelid
  where c.relnamespace = 'public'::regnamespace and c.relkind = 'r' and a.attnum > 0 and not a.attisdropped
    and has_column_privilege('authenticated', c.oid, a.attnum, 'UPDATE') $$,
  '칸 단위로도 직접 고칠 수 없어요');
select bag_eq($$
  select c.relname::text from pg_class c where c.relnamespace = 'public'::regnamespace and c.relkind in ('r', 'v') and has_table_privilege('anon', c.oid, 'SELECT') $$,
  array['config_meta', 'features', 'plan_features', 'plans', 'product_prices', 'products'],
  '로그인 전에는 요금제 안내 표만 읽어요');
select bag_eq($$
  select p.proname::text from pg_proc p
  where p.pronamespace = 'public'::regnamespace and has_function_privilege('anon', p.oid, 'EXECUTE')
    and not exists (select 1 from pg_depend d where d.objid = p.oid and d.deptype = 'e') $$,
  array['plan_defaults'], '로그인 전에 부를 수 있는 함수');
select bag_eq($$
  select p.proname::text from pg_proc p
  where p.pronamespace = 'public'::regnamespace and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    and not exists (select 1 from pg_depend d where d.objid = p.oid and d.deptype = 'e') $$,
  array['my_entitlements', 'plan_defaults'], '로그인한 사람이 부를 수 있는 함수');
select ok(not has_table_privilege('authenticated', 'public.' || t, 'SELECT'), t || '는 서버만 읽어요')
  from unnest(array['consents', 'naver_identities', 'notify_queue', 'open_plans', 'processed_requests', 'reports']) t;
create table public.made_later (id int);
select ok(not has_table_privilege('authenticated', 'public.made_later', 'SELECT'), '새로 만든 표는 저절로 열리지 않아요');

-- 읽기 정책: a와 b는 참여, c는 거절, d는 상관없는 사람
insert into auth.users (id) select pg_temp.u(n) from unnest(array['a', 'b', 'c', 'd']) n;
insert into profiles (id, nickname) values (pg_temp.u('a'), '하나곰'), (pg_temp.u('b'), '둘곰'), (pg_temp.u('c'), '셋곰'), (pg_temp.u('d'), '넷곰');
insert into challenges (id, kind, creator, days, criterion, status) values ('20000000-0000-0000-0000-000000000001', 'group', pg_temp.u('a'), 7, 'fewer_opens', 'active');
insert into challenge_members (challenge_id, user_id, accept)
  values ('20000000-0000-0000-0000-000000000001', pg_temp.u('a'), 'accepted'), ('20000000-0000-0000-0000-000000000001', pg_temp.u('b'), 'accepted'),
         ('20000000-0000-0000-0000-000000000001', pg_temp.u('c'), 'declined');
insert into challenge_days (challenge_id, user_id, day_key, opens) values ('20000000-0000-0000-0000-000000000001', pg_temp.u('a'), current_date, 3);

set local role authenticated;
select pg_temp.login('b');
select is((select count(*)::int from challenge_days), 1, '참여한 사람은 하루 횟수를 봐요');
select is((select count(*)::int from public_profiles), 3, '같은 도전에 있는 사람의 닉네임이 보여요');
select pg_temp.login('c');
select is((select count(*)::int from challenges), 1, '거절한 도전도 목록에는 남아요');
select is((select count(*)::int from challenge_days), 0, '거절한 사람은 다른 사람의 횟수를 볼 수 없어요');
select pg_temp.login('d');
select is((select count(*)::int from challenges), 0, '상관없는 사람에게는 도전이 안 보여요');
select is((select array_agg(nickname) from public_profiles), array['넷곰'], '상관없는 사람의 닉네임은 안 보여요');
reset role;
insert into blocks (blocker, blocked) values (pg_temp.u('a'), pg_temp.u('b'));
set local role authenticated;
select pg_temp.login('b');
select ok(not exists (select 1 from public_profiles where id = pg_temp.u('a')), '차단하면 닉네임이 안 보여요');
reset role;

-- 요청 횟수와 초대 코드
select is(array(select rate_hit('t', 2, 3600) from generate_series(1, 3)), array[true, true, false], '정한 횟수를 넘으면 막아요');
select ok(rate_hit('other', 2, 3600), '사람마다 따로 세요');
select ok(bool_and(new_invite_code() ~ '^[A-HJKMNP-Z2-9]{8}$'), '초대 코드 모양') from generate_series(1, 200);

-- 보호자 메일: 한 곳에서 부탁을 여러 개 만들어도 하루에 정한 만큼만 보내요
insert into guardian_requests (id, code, secret_hash, ip_hash)
  select ('10000000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid, 'SEC' || n, 's', 'same-ip' from generate_series(1, 21) n;
insert into guardian_mail_log (email_hash, request_id)
  select 'mail' || n, ('10000000-0000-0000-0000-0000000000' || lpad(n::text, 2, '0'))::uuid from generate_series(1, 20) n;
select throws_ok($$ select guardian_mail_start('10000000-0000-0000-0000-000000000021', null, 'x@example.com', 'mail21', 'v1', 'tok') $$,
  'P0001', 'MAIL_BUSY', '한 곳에서 보내는 메일 수를 막아요');

select * from finish();
rollback;
