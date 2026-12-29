package app.mumchit.engine

/** 시도 결과. Room attempt.outcome과 같은 이름이에요. 개발 스펙 5.1. */
enum class Outcome { PASSED, FREE_OPEN, EMERGENCY, GAVE_UP, LEFT, STAYED_AWAY, PAUSED_OPEN, UNLOCKED_OPEN, OUTSIDE_WINDOW, PENDING }

enum class Method { TYPING, MEDITATION }

sealed interface Decision {
    data object Ignore : Decision
    /** outcome이 null이면 새 시도로 세지 않아요(봐주기, 통과 시간 안). */
    data class Allow(val outcome: Outcome?, val toast: Boolean = false) : Decision
    data class Intervene(val method: Method) : Decision
}

/** 판정에 필요한 값. 시각은 모두 인자로 받아 테스트할 수 있게 해요. */
data class Now(val wallMs: Long, val elapsedMs: Long)

interface EngineState {
    fun isRestricted(pkg: String): Boolean
    fun isChallengeApp(pkg: String): Boolean
    fun withinReentryGrace(pkg: String, now: Now): Boolean
    fun passActive(pkg: String, now: Now): Boolean
    fun outsideWindow(pkg: String, now: Now): Boolean
    fun pauseActive(pkg: String, now: Now): Boolean
    fun unlockActive(pkg: String, now: Now): Boolean
    fun freeOpensLeft(pkg: String, now: Now): Int
    /** 정한 시간이 지나면 멈칫하는 앱이고, 그냥 쓸 시간이 남았는지 */
    fun freeTimeLeft(pkg: String): Boolean
    fun methodFor(pkg: String, now: Now): Method
}

/** 판정 순서. 기능 명세 4.1, 개발 스펙 4.3. 서버를 부르지 않아요. */
fun decide(pkg: String, now: Now, s: EngineState): Decision = when {
    !s.isRestricted(pkg) -> Decision.Ignore
    s.withinReentryGrace(pkg, now) -> Decision.Allow(outcome = null)
    s.passActive(pkg, now) -> Decision.Allow(outcome = null)
    !s.isChallengeApp(pkg) && s.outsideWindow(pkg, now) -> Decision.Allow(Outcome.OUTSIDE_WINDOW)
    s.pauseActive(pkg, now) -> Decision.Allow(Outcome.PAUSED_OPEN)
    s.unlockActive(pkg, now) -> Decision.Allow(Outcome.UNLOCKED_OPEN)
    s.freeOpensLeft(pkg, now) > 0 || s.freeTimeLeft(pkg) -> Decision.Allow(Outcome.FREE_OPEN, toast = true)
    else -> Decision.Intervene(s.methodFor(pkg, now))
}
