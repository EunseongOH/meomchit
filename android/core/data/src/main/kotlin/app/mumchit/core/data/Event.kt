package app.mumchit.core.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 이용 기록(행동 이벤트) 목록과 이벤트마다 남길 수 있는 속성. 뜻은 docs/events.md에 있어요.
 * 서버의 _shared/events.ts와 같아야 하고, `python3 scripts/check_events.py`가 확인해요.
 * 앱 이름과 패키지, 이용자가 쓴 글, 계정을 알 수 있는 값은 어디에도 넣지 않아요.
 */
enum class Event(val key: String, vararg val props: String) {
    APP_OPEN("app_open", "from"),
    SCREEN_VIEW("screen_view", "screen"),
    USAGE_SHARE("usage_share", "what", "on", "from"),
    ONBOARDING_PREVIEW("onboarding_preview", "tried"),
    ONBOARDING_DONE("onboarding_done", "goals", "apps", "rule", "free_n", "typing", "meditation", "escalate", "invited"),
    PERMISSION_CHANGE("permission_change", "kind", "on"),
    INTERVENTION_SHOWN("intervention_shown", "attempt", "method", "nth", "challenge"),
    INTERVENTION_STEP("intervention_step", "attempt", "step", "sentences", "cheer"),
    INTERVENTION_RESULT("intervention_result", "attempt", "method", "outcome", "seconds", "minutes", "reason", "challenge"),
    TIME_UP_RESULT("time_up_result", "method", "outcome", "seconds", "minutes"),
    LIMITED_OPEN("limited_open", "how", "nth", "challenge"),
    APP_ADD("app_add", "count"),
    APP_REMOVE("app_remove", "count"),
    RULE_CHANGE("rule_change", "rule", "free_n", "method", "meditation_sec", "pass_min", "reentry_sec", "escalate", "notify", "packs_off", "looser"),
    WINDOW_CHANGE("window_change", "what", "count"),
    SNOOZE("snooze", "option", "strict"),
    SNOOZE_END("snooze_end"),
    SENTENCE_CHANGE("sentence_change", "what", "count"),
    PACK_TOGGLE("pack_toggle", "pack", "on"),
    CHEER_ACTION("cheer_action", "what"),
    SETTING_CHANGE("setting_change", "key", "value"),
    RECORDS_RESET("records_reset"),
    LOGIN("login", "provider", "result"),
    SERVER_ACTION("server_action", "action", "result", "accept", "days", "criterion"),
    SHARE("share", "what", "how", "result"),
    INVITE_OPEN("invite_open", "from"),
    PUSH_SHOWN("push_shown", "type"),
    PUSH_OPEN("push_open", "type"),
    PURCHASE("purchase", "step", "product"),
    DAILY_STATE("daily_state", "apps", "rule_every", "typing", "meditation", "windows", "sentences", "challenges", "strict", "accessibility", "usage", "notifications", "battery"),
    ;

    /** 접근성 서비스가 알려 준 일에서 나온 기록. 접근성 안내에서 따로 동의한 사람 것만 남겨요. */
    val pause: Boolean get() = this in PAUSE

    /** 멈칫 앱을 쓰지 않을 때도 생기는 기록. 앱을 쓴 시간(session)에 넣지 않아요. */
    val background: Boolean get() = pause || this in BACKGROUND

    /** 목록에 있는 속성만, 숫자나 참거짓이나 짧은 영문 값만 남겨요. 그래서 패키지 이름(점)이나 쓴 글은 들어갈 수 없어요. */
    fun clean(given: Map<String, Any?>): JsonObject = JsonObject(buildMap {
        for (key in props) when (val v = given[key]) {
            is Boolean -> put(key, JsonPrimitive(v))
            is Int -> put(key, JsonPrimitive(v))
            is Long -> put(key, JsonPrimitive(v))
            is String -> if (WORD.matches(v)) put(key, JsonPrimitive(v))
        }
    })

    companion object {
        private val WORD = Regex("[A-Za-z0-9_,-]{1,80}")
        private val PAUSE = setOf(INTERVENTION_SHOWN, INTERVENTION_STEP, INTERVENTION_RESULT, TIME_UP_RESULT, LIMITED_OPEN)
        private val BACKGROUND = setOf(DAILY_STATE, PERMISSION_CHANGE, PUSH_SHOWN)
        val pauseKeys: List<String> = PAUSE.map { it.key }
    }
}
