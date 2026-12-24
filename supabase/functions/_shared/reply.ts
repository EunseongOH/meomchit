// 보호자가 보낸 답장 읽기. 동의한다고 분명하게 적었을 때만 동의로 봐요. 순수 함수라 테스트해요(reply_test.ts).

/** 동의 메일의 첫 줄. 메일 앱이 아래에 붙이는 원래 메일을 잘라내는 기준이에요. */
export const REPLY_LINE = "이 줄 위에 답장을 적어 주세요";

// 메일 앱이 원래 메일을 붙일 때 앞에 넣는 줄
const QUOTE = [
  /^\s*>/, /^\s*-{2,}\s*(original message|원본 메일|원본 메시지|전달된 메시지)/i, /^\s*_{10,}\s*$/,
  /^\s*(from|sent|to|subject|date|보낸 ?사람|보낸 ?날짜|받는 ?사람|제목|날짜)\s*:/i, /(작성|wrote)\s*:\s*$/i,
];

/** 새로 적은 부분만 남겨요. */
export function newPart(text: string): string {
  const lines = text.replace(/\r/g, "").split("\n");
  const end = lines.findIndex((l) => l.includes(REPLY_LINE) || QUOTE.some((q) => q.test(l)));
  return (end < 0 ? lines : lines.slice(0, end)).join("\n").trim();
}

const NO = /(비|부)동의|동의\s*(는|를|은|을)?\s*(하지|안|못|거부|거절|취소|철회)|(안|못)\s*동의|거절|거부/;
const YES = /동의\s*(해요|합니다|함|해|할게요|할께요|할게|하겠습니다|드려요|드립니다|했어요|했습니다)?\s*([.!~,)"'”’^ㅎㅋ]|$)/m;

/** true 동의, false 거절, null 알 수 없음 */
export function readReply(text: string): boolean | null {
  const said = newPart(text);
  // 긴 글이나 질문은 뜻을 넘겨짚지 않고 다시 안내해요.
  if (said.length > 500 || said.includes("?")) return null;
  if (NO.test(said)) return false;
  return YES.test(said) ? true : null;
}

/** 부재중 답장 같은 자동 메일에는 답하지 않아요. */
export function isAutomatic(headers: Record<string, string>): boolean {
  return (headers["auto-submitted"] ?? "no").toLowerCase() !== "no" || "x-autoreply" in headers || "x-autorespond" in headers ||
    /^(bulk|junk|auto_reply)$/i.test(headers["precedence"] ?? "");
}
