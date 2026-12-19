-- 닉네임 자동 부여(기능 명세 7.1). 첫 로그인 때 서버가 겹치지 않는 닉네임을 정하고, 사용자는 나중에 바꿀 수 있어요.
-- 형식: 긍정적인 형용사 + 동물이나 문구 이름 + 숫자. 닉네임 규칙(한글, 영문, 숫자 2~10자)을 늘 지켜요.

create or replace function public.generate_nickname()
returns text
language plpgsql
volatile
set search_path = public
as $$
declare
  -- 긍정적인 형용사
  adjectives text[] := array[
    '다정한', '씩씩한', '용감한', '상냥한', '명랑한', '든든한', '포근한', '산뜻한', '반짝이는', '따뜻한',
    '즐거운', '행복한', '멋진', '귀여운', '기특한', '당당한', '느긋한', '차분한', '빛나는', '신나는'
  ];
  -- 동물이나 문구 이름
  nouns text[] := array[
    '고래', '수달', '판다', '거북', '여우', '토끼', '다람쥐', '부엉이', '펭귄', '알파카',
    '해달', '고양이', '강아지', '사슴', '코알라', '햄스터',
    '연필', '지우개', '공책', '색연필', '크레용', '물감', '스티커', '필통', '도장', '책갈피',
    '만년필', '클립', '메모지', '형광펜'
  ];
  v_name text;
  v_digits int := 2;
begin
  for attempt in 1..40 loop
    -- 스무 번 넘게 겹치면 숫자를 한 자리 늘려요.
    if attempt > 20 then v_digits := 4; end if;
    v_name := adjectives[1 + floor(random() * array_length(adjectives, 1))::int]
      || nouns[1 + floor(random() * array_length(nouns, 1))::int]
      || lpad(floor(random() * power(10, v_digits))::int::text, v_digits, '0');
    -- 10자를 넘으면 다시 뽑아요.
    continue when char_length(v_name) > 10;
    if not exists (select 1 from profiles where nickname = v_name) then
      return v_name;
    end if;
  end loop;
  raise exception 'NICKNAME_EXHAUSTED';
end;
$$;

revoke all on function public.generate_nickname() from public, anon, authenticated;
