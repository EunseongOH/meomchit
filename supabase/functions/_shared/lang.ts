// 앱이 보내는 언어. 예전 앱은 보내지 않아서 null이에요.
export type Lang = "ko" | "en" | "ja";

export const appLang = (v: unknown): Lang | null => (v === "ko" || v === "en" || v === "ja" ? v : null);
