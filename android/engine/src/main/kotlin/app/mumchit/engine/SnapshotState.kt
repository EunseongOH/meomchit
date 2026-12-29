package app.mumchit.engine

import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.model.TimeWindow
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime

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
    /** 앱별 적용 시간대 */
    val windows: Map<String, List<TimeWindow>> = emptyMap(),
    val zoneId: String = "UTC",
    val challengeApps: Set<String> = emptySet(),
    val unlockGrants: Map<String, Long> = emptyMap(),
    /** 오늘 앱마다 쓴 시간(ms) */
    val usedMs: Map<String, Long> = emptyMap(),
) : EngineState {

    /** 메모리에만 두는 값. 재부팅하면 elapsedRealtime이 0부터라 모두 끝난 것으로 봐요. */
    data class Session(
        val passUntil: Map<String, Long> = emptyMap(),
        /** 그냥 열렸거나 통과해서 쓰다가 나간 시각 */
        val leftAt: Map<String, Long> = emptyMap(),
    )

    private fun app(pkg: String) = apps[pkg]?.takeIf { it.enabled }

    override fun isRestricted(pkg: String) = app(pkg) != null

    // 도전 앱은 시간대와 잠시 쉬기에서 빠져요(기능 명세 5장). 허락된 해제는 다음 PR에서 채워요.
    override fun isChallengeApp(pkg: String) = pkg in challengeApps

    /** 정한 시간에만 멈칫하는 앱이 지금 시간대 밖인지. 시간대가 하나도 없으면 하루 종일로 봐요. */
    override fun outsideWindow(pkg: String, now: Now): Boolean {
        val a = app(pkg) ?: return false
        if (a.windowMode != RestrictedAppEntity.WINDOW_WINDOWS) return false
        val list = windows[pkg].orEmpty()
        if (list.isEmpty()) return false
        val local = Instant.fromEpochMilliseconds(now.wallMs).toLocalDateTime(TimeZone.of(zoneId))
        return !TimeWindow.anyCovers(list, local.dayOfWeek.isoDayNumber, local.hour * 60 + local.minute)
    }
    // 도전 앱은 허락받은 경우에만 쉬어요(5단계). 지금은 도전이 없어서 모든 제한 앱이 쉬어요.
    override fun pauseActive(pkg: String, now: Now) =
        !isChallengeApp(pkg) && pause?.isActive(now.wallMs, now.elapsedMs) == true
    /** 도전 앱의 허락받은 해제 기간. 서버가 정한 끝 시각이라 벽시계로 비교해요(개발 스펙 4.4). */
    override fun unlockActive(pkg: String, now: Now) = (unlockGrants[pkg] ?: 0L) > now.wallMs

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

    /** 정한 시간 중 남은 시간. 시간 규칙이 아니면 null */
    fun timeLeftMs(pkg: String): Long? {
        val a = app(pkg)?.takeIf { it.rule == RestrictedAppEntity.RULE_TIME } ?: return null
        return TimeLimit.leftMs(a.timeMin, usedMs[pkg] ?: 0)
    }

    override fun freeTimeLeft(pkg: String): Boolean = timeLeftMs(pkg)?.let(TimeLimit::canOpen) ?: false

    /** 지금 쓰는 시간을 오늘 쓴 시간에 넣을지. 규칙과 상관없이 그냥 열어 주는 동안은 빼요. */
    fun countsTime(pkg: String, now: Now): Boolean = isRestricted(pkg) && !pauseActive(pkg, now) && !unlockActive(pkg, now) &&
        (isChallengeApp(pkg) || !outsideWindow(pkg, now))

    override fun methodFor(pkg: String, now: Now): Method = when (app(pkg)?.method) {
        RestrictedAppEntity.METHOD_MEDITATION -> Method.MEDITATION
        RestrictedAppEntity.METHOD_BOTH -> {
            // 번갈아: 오늘 멈칫 화면을 본 횟수가 짝수면 문장, 홀수면 명상
            val seen = Outcome.entries.filter { it in INTERVENED }.sumOf { todayCounts[pkg to it] ?: 0 }
            if (seen % 2 == 0) Method.TYPING else Method.MEDITATION
        }
        else -> Method.TYPING
    }

    /** 오늘 이 앱에서 멈칫 화면을 본 횟수(지금 것 포함) */
    fun interventionsToday(pkg: String): Int = INTERVENED.sumOf { todayCounts[pkg to it] ?: 0 }

    companion object {
        val INTERVENED = setOf(Outcome.PASSED, Outcome.GAVE_UP, Outcome.LEFT, Outcome.STAYED_AWAY, Outcome.EMERGENCY, Outcome.PENDING)
    }
}
