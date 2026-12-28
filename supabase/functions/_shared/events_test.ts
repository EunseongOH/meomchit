import { assertEquals } from "jsr:@std/assert@1";
import { cleanEvent } from "./events.ts";

const id = "00000000-0000-4000-8000-000000000001";
const now = Date.parse("2026-12-28T00:00:00Z");

Deno.test("목록에 있는 속성만 남겨요", () => {
  const e = cleanEvent({ id, name: "app_add", at: now - 1000, props: { count: 2, pkg: "com.instagram.android" } }, now);
  assertEquals(e?.props, { count: 2 });
  assertEquals(e?.at, "2026-12-27T23:59:59.000Z");
});

Deno.test("패키지 이름이나 이용자가 쓴 글은 값으로도 들어가지 않아요", () => {
  for (const value of ["com.instagram.android", "오늘은 쉬자", "a b", ""]) {
    assertEquals(cleanEvent({ id, name: "setting_change", at: now, props: { key: "x", value } }, now)?.props, { key: "x" });
  }
});

Deno.test("모르는 이벤트와 잘못된 값은 버려요", () => {
  for (const bad of [null, 1, {}, { id, name: "nope", at: now }, { id, name: "toString", at: now }, { id: "1", name: "app_open", at: now }, { id, name: "app_open", at: "x" }]) {
    assertEquals(cleanEvent(bad, now), null);
  }
});

Deno.test("앞선 시계와 아주 오래된 시각을 맞춰요", () => {
  assertEquals(cleanEvent({ id, name: "app_open", at: now + 9e9 }, now)?.at, "2026-12-28T00:00:00.000Z");
  assertEquals(cleanEvent({ id, name: "app_open", at: 0 }, now)?.at, "2026-09-29T00:00:00.000Z");
});
