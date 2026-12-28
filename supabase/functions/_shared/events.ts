// 이용 기록(행동 이벤트) 목록. 여기 없는 이름이나 속성은 저장하지 않아요.
// 앱의 core/data Event.kt, docs/events.md와 같아야 하고 scripts/check_events.py가 확인해요.
export const EVENTS: Record<string, string[]> = {
  app_open: ["from"],
  screen_view: ["screen"],
  usage_share: ["what", "on", "from"],
  onboarding_preview: ["tried"],
  onboarding_done: ["goals", "apps", "rule", "free_n", "typing", "meditation", "escalate", "invited"],
  permission_change: ["kind", "on"],
  intervention_shown: ["attempt", "method", "nth", "challenge"],
  intervention_step: ["attempt", "step", "sentences", "cheer"],
  intervention_result: ["attempt", "method", "outcome", "seconds", "minutes", "reason", "challenge"],
  time_up_result: ["method", "outcome", "seconds", "minutes"],
  limited_open: ["how", "nth", "challenge"],
  app_add: ["count"],
  app_remove: ["count"],
  rule_change: ["rule", "free_n", "method", "meditation_sec", "pass_min", "reentry_sec", "escalate", "notify", "packs_off", "looser"],
  window_change: ["what", "count"],
  snooze: ["option", "strict"],
  snooze_end: [],
  sentence_change: ["what", "count"],
  pack_toggle: ["pack", "on"],
  cheer_action: ["what"],
  setting_change: ["key", "value"],
  records_reset: [],
  login: ["provider", "result"],
  server_action: ["action", "result", "accept", "days", "criterion"],
  share: ["what", "how", "result"],
  invite_open: ["from"],
  push_shown: ["type"],
  push_open: ["type"],
  purchase: ["step", "product"],
  daily_state: ["apps", "rule_every", "typing", "meditation", "windows", "sentences", "challenges", "strict", "accessibility", "usage", "notifications", "battery"],
};

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
export const isId = (v: unknown): v is string => typeof v === "string" && UUID.test(v);

// 점과 띄어쓰기, 한글을 받지 않아서 앱의 패키지 이름이나 이용자가 쓴 글이 실수로 들어와도 저장되지 않아요.
const WORD = /^[A-Za-z0-9_,-]{1,80}$/;

export type EventRow = {
  id: string; name: string; at: string; session: string | null; app: string | null; lang: string | null;
  props: Record<string, string | number | boolean>;
};

const text = (v: unknown, max: number) => typeof v === "string" && v.length > 0 ? v.slice(0, max) : null;

/** 앱이 보낸 이벤트 하나를 목록에 있는 것만 남겨 정리해요. 모르는 이벤트는 null이에요. */
export function cleanEvent(raw: unknown, now = Date.now()): EventRow | null {
  if (!raw || typeof raw !== "object") return null;
  const e = raw as Record<string, unknown>;
  const name = String(e.name ?? "");
  const allowed = Object.hasOwn(EVENTS, name) ? EVENTS[name] : null;
  if (!allowed || !isId(e.id) || typeof e.at !== "number" || !Number.isFinite(e.at)) return null;
  const props: EventRow["props"] = {};
  const given = (e.props && typeof e.props === "object" ? e.props : {}) as Record<string, unknown>;
  for (const key of allowed) {
    const v = given[key];
    if (typeof v === "boolean" || (typeof v === "number" && Number.isFinite(v)) || (typeof v === "string" && WORD.test(v))) props[key] = v;
  }
  // 휴대폰 시계가 틀렸을 수 있어요. 앞선 시각은 지금으로, 너무 오래된 것은 90일 전으로 맞춰요.
  const at = Math.min(now, Math.max(e.at, now - 90 * 86_400_000));
  return { id: e.id, name, at: new Date(at).toISOString(), session: isId(e.session) ? e.session : null,
    app: text(e.app, 40), lang: text(e.lang, 8), props };
}
