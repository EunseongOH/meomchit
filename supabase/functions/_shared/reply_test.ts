import { assert, assertEquals } from "jsr:@std/assert@1";
import { isAutomatic, newPart, readReply, REPLY_LINE } from "./reply.ts";
import { consentMail } from "./guardian_mails.ts";
import { htmlToText, verifyWebhook } from "./mail.ts";

const asked = consentMail("김영희", "agree-x@mail.example.com", "2026-12-31T00:00:00Z");
const quoted = asked.text.split("\n").map((l) => `> ${l}`).join("\n");

Deno.test("동의한다고 적은 답장", () => {
  for (const t of ["동의해요", "동의합니다.", "네, 동의합니다", "동의", "동의함", "보호자로서 동의해요!", "안녕하세요\n동의합니다\n감사합니다", "“동의해요”", "동의해요\n\n네이버 메일 앱에서 보냄", "동의 합니다"]) {
    assertEquals(readReply(t), true, t);
  }
});

Deno.test("동의하지 않는다고 적은 답장", () => {
  for (const t of ["동의하지 않아요", "동의 안 해요", "동의 못 합니다", "동의는 하지 않을게요", "비동의", "거절합니다", "안 동의해요"]) assertEquals(readReply(t), false, t);
});

Deno.test("뜻이 분명하지 않으면 넘겨짚지 않아요", () => {
  for (const t of ["", "네", "이게 뭔가요", "동의하면 뭐가 달라지나요", "동의해요?", "동의 방법을 알려 주세요", "동의합니다 ".repeat(100)]) assertEquals(readReply(t), null, t);
});

Deno.test("메일 앱이 붙인 원래 메일은 읽지 않아요", () => {
  const styles = [
    `\n\n2026년 12월 25일 (금) 오전 9:00, 멈칫 <hello@mail.example.com>님이 작성:\n\n${quoted}`,
    `\n\n-----Original Message-----\nFrom: "멈칫"\nSubject: ${asked.subject}\n\n${asked.text}`,
    `\n\n________________________________\n보낸 사람: 멈칫\n제목: ${asked.subject}\n${asked.text}`,
    `\n\n${asked.text}`,
    `\n\n${htmlToText(asked.html)}`,
  ];
  for (const s of styles) {
    assertEquals(readReply("동의해요" + s), true, s.slice(0, 60));
    assertEquals(readReply("동의하지 않아요" + s), false, s.slice(0, 60));
    assertEquals(readReply("궁금한 게 있어요" + s), null, s.slice(0, 60));
    assertEquals(readReply(s), null, s.slice(0, 60));
  }
});

Deno.test("동의 메일은 답장 줄로 시작하고, 제목에는 동의라는 말이 없어요", () => {
  assert(asked.text.split("\n")[0].includes(REPLY_LINE));
  assertEquals(newPart(htmlToText(asked.html)), "");
  assert(!asked.subject.includes("동의"));
});

Deno.test("자동으로 온 답장", () => {
  assert(isAutomatic({ "auto-submitted": "auto-replied" }));
  assert(!isAutomatic({ "auto-submitted": "no" }));
  assert(!isAutomatic({}));
});

Deno.test("웹훅 서명", async () => {
  // Svix 문서의 예시 값
  const secret = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
  const raw = '{"test": 2432232314}';
  const h = new Headers({ "svix-id": "msg_p5jXN8AQM9LWM0D4loKWxJek", "svix-timestamp": "1614265330", "svix-signature": "v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=" });
  assert(await verifyWebhook(h, raw, secret, 1614265330_000));
  assert(!await verifyWebhook(h, raw + " ", secret, 1614265330_000));
  assert(!await verifyWebhook(h, raw, secret, 1614266330_000), "오래된 요청");
  assert(!await verifyWebhook(h, raw, "", 1614265330_000));
});
