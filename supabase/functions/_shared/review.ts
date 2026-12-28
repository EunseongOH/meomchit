// 앱 심사자 전용 로그인의 아이디와 비밀번호 확인. 값은 Supabase 비밀 값에만 있어요.
import { ApiError, sameSecret } from "./http.ts";

/** 누구나 부를 수 있는 함수라서, 짧아서 맞혀 볼 수 있는 비밀번호로는 켜지지 않게 해요. */
export const MIN_PASSWORD = 20;

/** 비밀 값이 없거나 짧으면 꺼진 상태예요. 꺼졌는지 틀렸는지는 구분해서 알려 주지 않아요. */
export async function checkReviewLogin(
  given: { id: unknown; password: unknown },
  expected: { id?: string; password?: string },
): Promise<void> {
  const denied = new ApiError("REVIEW_LOGIN_INVALID", 401);
  if (!expected.id || !expected.password || expected.password.length < MIN_PASSWORD) throw denied;
  const id = await sameSecret(String(given.id ?? "").trim(), expected.id);
  const password = await sameSecret(String(given.password ?? "").trim(), expected.password);
  if (!id || !password) throw denied;
}
