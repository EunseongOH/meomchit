// 이용 기록 모으기. 멈칫 화면 기록은 동의한 휴대폰에서만 와요. 로그인하지 않아도 보내고, 로그인했어도 계정과 잇지 않아요(docs/events.md).
// 이벤트마다 id가 있어서 같은 묶음을 다시 보내도 한 번만 저장돼요.
import { ApiError, publicHandler, sqlError } from "../_shared/http.ts";
import { cleanEvent, isId } from "../_shared/events.ts";

const MAX_EVENTS = 200;

Deno.serve(publicHandler("events-ingest", async (admin, body) => {
  if (!isId(body.install)) throw new ApiError("BAD_REQUEST", 400, { field: "install" });

  // 기록을 끄면 그동안 보낸 것을 지워요.
  if (body.action === "forget") {
    const { error } = await admin.rpc("events_forget", { p_install: body.install, p_pause_only: body.pause_only === true });
    if (error) throw error;
    return { ok: true };
  }

  if (!Array.isArray(body.events) || body.events.length > MAX_EVENTS) throw new ApiError("BAD_REQUEST", 400, { field: "events" });
  const rows = body.events.map((e) => cleanEvent(e)).filter((e) => e !== null);
  if (rows.length === 0) return { stored: 0 };
  const { data, error } = await admin.rpc("events_ingest", {
    p_install: body.install,
    p_os: Number.isInteger(body.os) && Number(body.os) > 0 && Number(body.os) < 1000 ? body.os : null,
    p_signed_in: body.signed_in === true,
    p_plus: body.plus === true,
    p_events: rows,
  });
  sqlError(error, { EVENTS_LIMIT: 429 });
  return { stored: data };
}));
