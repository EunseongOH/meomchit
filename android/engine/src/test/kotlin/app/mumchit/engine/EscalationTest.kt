package app.mumchit.engine

import app.mumchit.core.data.PauseState
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscalationTest {
    @Test fun `꺼져 있으면 늘지 않아요`() = assertEquals(0, Escalation.step(10, on = false))

    @Test fun `세 번마다 한 단계, 최대 두 단계`() {
        assertEquals(0, Escalation.step(3, on = true))
        assertEquals(1, Escalation.step(4, on = true))
        assertEquals(2, Escalation.step(30, on = true))
        assertEquals(90, Escalation.meditationSec(60, 1))
    }

    @Test fun `내 문장은 고른 앱에서만`() {
        val mine = listOf(
            SentenceEntity("1", "인스타 전용", pkgs = "insta"),
            SentenceEntity("2", "모든 앱"),
            SentenceEntity("3", "꺼둠", enabled = false),
        )
        assertEquals(listOf(listOf("모든 앱"), listOf("고전")), SentencePick.pools("yt", mine, listOf("고전"), listOf("기본")))
        assertEquals(listOf(listOf("인스타 전용", "모든 앱")), SentencePick.pools("insta", mine, emptyList(), listOf("기본")))
        assertEquals(listOf(listOf("기본")), SentencePick.pools("yt", emptyList(), emptyList(), listOf("기본")))
    }

    @Test fun `시간대 밖이면 그냥 열려요`() {
        val app = RestrictedAppEntity(pkg = "a", label = "A", windowMode = RestrictedAppEntity.WINDOW_WINDOWS, addedAt = 0)
        // 2026-12-19(토) 12:00 UTC
        val noonSat = Now(wallMs = 1_797_681_600_000L, elapsedMs = 0)
        val night = SnapshotState(mapOf("a" to app), emptyMap(), SnapshotState.Session(),
            windows = mapOf("a" to listOf(TimeWindow(TimeWindow.EVERY_DAY, 22 * 60, 7 * 60))), zoneId = "UTC")
        assertTrue(night.outsideWindow("a", noonSat))
        val weekend = night.copy(windows = mapOf("a" to listOf(TimeWindow(TimeWindow.WEEKEND, 0, 0))))
        assertFalse(weekend.outsideWindow("a", noonSat))
        assertFalse(night.copy(windows = emptyMap()).outsideWindow("a", noonSat))
    }

    @Test fun `도전 앱은 시간대와 쉬기에서 빠져요`() {
        val app = RestrictedAppEntity(pkg = "a", label = "A", windowMode = RestrictedAppEntity.WINDOW_WINDOWS, addedAt = 0)
        val noonSat = Now(wallMs = 1_797_681_600_000L, elapsedMs = 1_000)
        val s = SnapshotState(mapOf("a" to app), emptyMap(), SnapshotState.Session(),
            pause = PauseState(untilWall = Long.MAX_VALUE, startedElapsed = 0, durationMs = Long.MAX_VALUE),
            windows = mapOf("a" to listOf(TimeWindow(TimeWindow.EVERY_DAY, 22 * 60, 7 * 60))), zoneId = "UTC", challengeApps = setOf("a"))
        assertTrue(s.isChallengeApp("a"))
        assertFalse(s.pauseActive("a", noonSat))
        assertTrue(decide("a", noonSat, s) is Decision.Intervene || decide("a", noonSat, s) is Decision.Allow)
        assertFalse(decide("a", noonSat, s) == Decision.Allow(Outcome.OUTSIDE_WINDOW))
    }

    @Test fun `허락받은 해제 기간에는 열리고 횟수에 들어가요`() {
        val app = RestrictedAppEntity(pkg = "a", label = "A", rule = RestrictedAppEntity.RULE_EVERY, addedAt = 0)
        val now = Now(wallMs = 1_000_000, elapsedMs = 1)
        val s = SnapshotState(mapOf("a" to app), emptyMap(), SnapshotState.Session(), challengeApps = setOf("a"), unlockGrants = mapOf("a" to 2_000_000))
        assertEquals(Decision.Allow(Outcome.UNLOCKED_OPEN), decide("a", now, s))
        assertTrue(decide("a", now.copy(wallMs = 3_000_000), s) is Decision.Intervene)
    }
}
