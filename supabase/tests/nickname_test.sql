create extension if not exists pgtap with schema extensions;
begin;
select plan(6);

-- 같은 형식의 이름 200개를 미리 써 두고, 새로 만든 이름이 겹치지 않는지 봐요.
insert into auth.users (id)
  select ('00000000-0000-0000-0000-' || lpad(to_hex(i), 12, '0'))::uuid from generate_series(1, 200) i;
insert into profiles (id, nickname)
  select ('00000000-0000-0000-0000-' || lpad(to_hex(i), 12, '0'))::uuid, generate_nickname() from generate_series(1, 200) i
  on conflict do nothing;

create temp table made as select generate_nickname() as name from generate_series(1, 300);

select ok((select bool_and(name ~ '^[가-힣a-zA-Z0-9]{2,10}$') from made), '닉네임 규칙(한글, 영문, 숫자 2~10자)을 지켜요');
select ok((select bool_and(generate_nickname('en') ~ '^[A-Za-z]{7,8}[0-9]{2,3}$') from generate_series(1, 200)), '영어 이름은 영문과 숫자로만 지어요');
select ok((select bool_and(name ~ '^[ぁ-ゖァ-ヺー]+[0-9]{2,3}$' and char_length(name) <= 10) from (select generate_nickname('ja') as name from generate_series(1, 200)) j), '일본어 이름은 가나와 숫자로만 지어요');
select is((select count(*)::int from made m join profiles p on p.nickname = m.name), 0, '이미 쓰는 닉네임은 주지 않아요');
select ok((select bool_and(name ~ '[0-9]{2,4}$') from made), '끝에 숫자가 붙어요');
select ok(not has_function_privilege('authenticated', 'public.generate_nickname(text)', 'execute'),
  '앱에서 바로 부르지 못하고 Edge Function으로만 불러요');

select * from finish();
rollback;
