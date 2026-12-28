// 첫 로그인 화면에 미리 채울 닉네임. 저장하지 않고 후보만 돌려줘요. 기능 명세 7.1.
import { handler } from "../_shared/http.ts";
import { generateNickname } from "../_shared/nickname.ts";

Deno.serve(handler("nickname-suggest", async ({ admin, body }) => {
  return { nickname: await generateNickname(admin, body.lang) };
}, { limit: [60, 3600] }));
