package app.mumchit.engine

import app.mumchit.core.data.RestrictedAppEntity

/**
 * 판정 시점의 상태 묶음. Room에서 읽은 규칙, 오늘 시도 수, 메모리의 세션 값으로 만들어요.
 * 순수 데이터라 단위 테스트에서 그대로 만들 수 있어요.
 */
data class SnapshotState(
    val apps: Map<String, RestrictedAppEntity>,
    /** 오늘 날짜 키의 (패키지, outcome) 별 시도 수 */
    val todayCounts: Map<Pair<String, Outcome>, Int>,
    val session: Session,
    val pause: app.mumchit.core.data.PauseState? = null,
) : EngineState {

    /** 메모리에만 두는 값. 재부팅하면 elapsedRealtime이 0부터라 모두 끝난 것으로 봐요. */
    data class Session(
        val passUntil: Map<String, Long> = emptyMap(),
        /** 그냥 열렸거나 통과해서 쓰다가 나간 시각 */
        val leftAt: Map<String, Long> = emptyMap(),
    )

    private fun app(pkg: String) = apps[pkg]?.takeIf { it.enabled }

    override fun isRestricted(pkg: String) = app(pkg) != null

    // 도전, 시간대, 허락된 해제는 3단계 3/3과 5단계에서 채워요.
    override fun isChallengeApp(pkg: String) = false
    override fun outsideWindow(pkg: String, now: Now) = false
    // 도전 앱은 허락받은 경우에만 쉬어요(5단계). 지금은 도전이 없어서 모든 제한 앱이 쉬어요.
    override fun pauseActive(pkg: String, now: Now) =
        !isChallengeApp(pkg) && pause?.isActive(now.wallMs, now.elapsedMs) == true
    override fun unlockActive(pkg: String, now: Now) = false

    override fun withinReentryGrace(pkg: String, now: Now): Boolean {
        val left = session.leftAt[pkg] ?: return false
        val grace = (app(pkg)?.reentrySec ?: 0) * 1_000L
        return now.elapsedMs >= left && now.elapsedMs - left <= grace
    }

    override fun passActive(pkg: String, now: Now): Boolean {
        val until = session.passUntil[pkg] ?: return false
        return until > now.elapsedMs
    }

    override fun freeOpensLeft(pkg: String, now: Now): Int {
        val a = app(pkg) ?: return 0
        if (a.rule != RestrictedAppEntity.RULE_N_FREE) return 0
        val used = todayCounts[pkg to Outcome.FREE_OPEN] ?: 0
        return (a.freeN - used).coerceAtLeast(0)
    }

    override fun methodFor(pkg: String, now: Now): Method = when (app(pkg)?.method) {
        RestrictedAppEntity.METHOD_MEDITATION -> Method.MEDITATION
        RestrictedAppEntity.METHOD_BOTH -> {
            // 번갈아: 오늘 멈칫 화면을 본 횟수가 짝수면 문장, 홀수면 명상
            val seen = Outcome.entries.filter { it in INTERVENED }.sumOf { todayCounts[pkg to it] ?: 0 }
            if (seen % 2 == 0) Method.TYPING else Method.MEDITATION
        }
        else -> Method.TYPING
    }

    companion object {
        val INTERVENED = setOf(Outcome.PASSED, Outcome.GAVE_UP, Outcome.LEFT, Outcome.EMERGENCY, Outcome.PENDING)
    }
}
