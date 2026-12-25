// 준비된 표현의 글. 저장은 번호(preset:cheer.1)로 하고, 내 정보 파일처럼 서버가 글로 보여줄 때만 써요.
// 앱의 cheer_presets, bet_presets와 순서까지 같아야 해요(scripts/check_strings.py가 확인해요).
import type { Lang } from "./lang.ts";

const PRESETS: Record<Lang, Record<string, string[]>> = {
  ko: {
    cheer: ["오늘도 같이 해보자", "나도 지금 쉬는 중이야", "잘하고 있어", "조금만 더 힘내자", "멋지다, 이대로 가자", "천천히 해도 괜찮아", "고마워, 덕분에 힘이 나", "끝나면 같이 놀자"],
    bet: ["설거지하기", "소원 들어주기", "간식 사기", "커피 사기", "저녁 차리기", "노래 한 곡 부르기"],
  },
  en: {
    cheer: ["Let’s do this together today", "I’m taking a break right now, too", "You’re doing great", "You’ve got this, just a little more", "Nice, keep it going", "It’s okay to take it slow", "Thanks, you keep me going", "Let’s hang out when this is over"],
    bet: ["Do the dishes", "Grant one wish", "Buy snacks", "Buy coffee", "Make dinner", "Sing a song"],
  },
  ja: {
    cheer: ["今日もいっしょにがんばろう", "私もいま休んでるよ", "いい感じだよ", "あと少し、がんばろう", "すごい、その調子", "ゆっくりで大丈夫だよ", "ありがとう、励みになってるよ", "終わったらいっしょに遊ぼう"],
    bet: ["皿洗いをする", "お願いをひとつ聞く", "おやつをおごる", "コーヒーをおごる", "夕食を作る", "1曲歌う"],
  },
};

/** 글 안의 번호를 모두 그 언어의 글로 바꿔요. */
export const presetText = (text: string, lang: Lang) =>
  text.replace(/preset:(cheer|bet)\.(\d+)/g, (code, kind, n) => PRESETS[lang][kind][Number(n) - 1] ?? code);
