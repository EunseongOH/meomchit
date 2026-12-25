-- 닉네임 자동 부여를 언어별로(기능 명세 7.1). 영어와 일본어 이용자에게는 그 언어의 이름을 골라 줘요.
-- 형식은 같아요: 긍정적인 형용사 + 동물이나 문구 이름 + 숫자. 언제나 2~10자예요.
-- 예전 함수는 인자가 없어서, 언어를 보내지 않는 예전 앱도 한국어 이름을 그대로 받아요.

drop function public.generate_nickname();

create function public.generate_nickname(p_lang text default 'ko')
returns text
language plpgsql
volatile
set search_path = public
as $$
declare
  adjectives text[];
  nouns text[];
  v_name text;
  v_digits int := 2;
begin
  if p_lang = 'en' then
    adjectives := array[
      'Calm', 'Kind', 'Cozy', 'Warm', 'Glad', 'Neat', 'Bold', 'Wise', 'Soft', 'Keen',
      'Happy', 'Merry', 'Sunny', 'Brave', 'Lucky', 'Jolly', 'Comfy', 'Fresh'
    ];
    nouns := array[
      'Fox', 'Owl', 'Bee', 'Elk', 'Pen', 'Cup',
      'Seal', 'Deer', 'Bear', 'Wren', 'Dove', 'Swan', 'Duck', 'Lark', 'Frog', 'Fawn', 'Leaf', 'Book'
    ];
  elsif p_lang = 'ja' then
    adjectives := array[
      'のんびり', 'にこにこ', 'ほのぼの', 'きらきら', 'ふんわり', 'わくわく', 'ゆったり', 'ぽかぽか',
      'すやすや', 'るんるん', 'もこもこ', 'ほっこり'
    ];
    nouns := array[
      'くじら', 'カワウソ', 'パンダ', 'カメ', 'きつね', 'うさぎ', 'リス', 'フクロウ', 'ペンギン', 'アルパカ',
      'ラッコ', 'ねこ', 'いぬ', 'シカ', 'コアラ', 'えんぴつ', 'ノート', 'クレヨン', 'しおり', 'スタンプ'
    ];
  else
    adjectives := array[
      '다정한', '씩씩한', '용감한', '상냥한', '명랑한', '든든한', '포근한', '산뜻한', '반짝이는', '따뜻한',
      '즐거운', '행복한', '멋진', '귀여운', '기특한', '당당한', '느긋한', '차분한', '빛나는', '신나는'
    ];
    nouns := array[
      '고래', '수달', '판다', '거북', '여우', '토끼', '다람쥐', '부엉이', '펭귄', '알파카',
      '해달', '고양이', '강아지', '사슴', '코알라', '햄스터',
      '연필', '지우개', '공책', '색연필', '크레용', '물감', '스티커', '필통', '도장', '책갈피',
      '만년필', '클립', '메모지', '형광펜'
    ];
  end if;

  for attempt in 1..80 loop
    -- 스무 번 넘게 겹치면 숫자를 늘려요. 영어와 일본어는 낱말이 길어서 한 자리만 늘려요.
    if attempt > 20 then v_digits := case when p_lang in ('en', 'ja') then 3 else 4 end; end if;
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

revoke all on function public.generate_nickname(text) from public, anon, authenticated;
