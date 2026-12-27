// 닉네임 규칙과 자동 부여. 기능 명세 7.1.
import type { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { ApiError } from "./http.ts";

export const NICKNAME = /^[가-힣ぁ-ゖァ-ヺー一-鿿々a-zA-Z0-9]{2,10}$/;

// 운영자처럼 보이는 이름은 쓸 수 없어요. 초대 링크에 "멈칫운영자님이 보냈어요"처럼 보이면 믿고 누르게 돼요.
const RESERVED = /멈칫|운영자|관리자|고객센터|restnote|meomchit|mumchit|^admin|^official|^support|運営|公式|管理者/i;

/** 규칙에 맞지 않으면 NICKNAME_INVALID, 운영자처럼 보이면 NICKNAME_TAKEN */
export function checkNickname(raw: unknown): string {
  const nickname = String(raw ?? "").trim();
  if (!NICKNAME.test(nickname)) throw new ApiError("NICKNAME_INVALID", 422);
  if (RESERVED.test(nickname)) throw new ApiError("NICKNAME_TAKEN", 409);
  return nickname;
}

/** 다른 사람이 쓰고 있으면 NICKNAME_TAKEN */
export async function ensureFree(admin: SupabaseClient, nickname: string, userId: string) {
  const { data: taken } = await admin
    .from("profiles")
    .select("id")
    .eq("nickname", nickname)
    .neq("id", userId)
    .maybeSingle();
  if (taken) throw new ApiError("NICKNAME_TAKEN", 409);
}

/** 서버가 정하는 겹치지 않는 닉네임. 언어를 보내지 않는 예전 앱에는 한국어 이름을 줘요. */
export async function generateNickname(admin: SupabaseClient, lang?: unknown): Promise<string> {
  const { data, error } = await admin.rpc("generate_nickname", { p_lang: lang === "en" || lang === "ja" ? lang : "ko" });
  if (error) throw error;
  return String(data);
}
