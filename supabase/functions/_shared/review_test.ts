import { assertEquals, assertRejects } from "jsr:@std/assert@1";
import { ApiError } from "./http.ts";
import { checkReviewLogin, MIN_PASSWORD } from "./review.ts";

const password = "x".repeat(MIN_PASSWORD);

Deno.test("심사자 로그인: 둘 다 맞을 때만 들어가요", async () => {
  await checkReviewLogin({ id: " reviewer ", password }, { id: "reviewer", password });
  for (const given of [{ id: "reviewer", password: password + "y" }, { id: "other", password }, { id: undefined, password: undefined }]) {
    const e = await assertRejects(() => checkReviewLogin(given, { id: "reviewer", password }), ApiError);
    assertEquals(e.status, 401);
  }
});

Deno.test("심사자 로그인: 비밀 값이 없거나 짧으면 꺼져 있어요", async () => {
  await assertRejects(() => checkReviewLogin({ id: "", password: "" }, {}), ApiError);
  await assertRejects(() => checkReviewLogin({ id: "", password: "" }, { id: "", password: "" }), ApiError);
  await assertRejects(() => checkReviewLogin({ id: "reviewer", password: "short" }, { id: "reviewer", password: "short" }), ApiError);
});
