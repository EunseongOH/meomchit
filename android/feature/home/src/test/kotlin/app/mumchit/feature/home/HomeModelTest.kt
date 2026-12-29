package app.mumchit.feature.home

import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SnoozeEntity
import app.mumchit.core.data.UsageDayEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class HomeModelTest {
    private fun a(pkg: String, outcome: String) = AttemptEntity(id = "$pkg$outcome${Math.random()}", pkg = pkg, startedAt = 0, dayKey = "2026-12-19", outcome = outcome)
    private val insta = RestrictedAppEntity(pkg = "insta", label = "인스타그램", freeN = 3)

    @Test fun `PENDING은 시도로 세지 않아요`() {
        val t = HomeModel.totals(listOf(a("insta", "PENDING"), a("insta", "GAVE_UP"), a("insta", "FREE_OPEN")))
        assertEquals(2, t.attempts)
        assertEquals(1, t.gaveUp)
        assertEquals(1, t.opened)
    }

    @Test fun `시도는 참음과 열림의 합이고 나갔다가 곧 다시 연 것은 세지 않아요`() {
        val opened = listOf("PASSED", "FREE_OPEN", "EMERGENCY", "PAUSED_OPEN", "UNLOCKED_OPEN", "OUTSIDE_WINDOW").map { a("insta", it) }
        val list = opened + a("insta", "GAVE_UP") + a("insta", "STAYED_AWAY") + a("insta", "LEFT") + a("insta", "LEFT") + a("insta", "PENDING")
        assertEquals(HomeModel.Totals(attempts = 8, gaveUp = 2, opened = 6), HomeModel.totals(list))
        assertEquals("앱별 숫자도 같은 기준이에요", HomeModel.totals(list), HomeModel.rows(listOf(insta), list).single().counts)
    }

    @Test fun `그냥 열기 남은 횟수`() {
        val rows = HomeModel.rows(listOf(insta), listOf(a("insta", "FREE_OPEN"), a("insta", "FREE_OPEN")))
        assertEquals(1, rows.single().freeLeft)
    }

    @Test fun `시간 규칙은 남은 시간을 보여줘요`() {
        val time = insta.copy(rule = RestrictedAppEntity.RULE_TIME, timeMin = 30)
        fun row(ms: Long) = HomeModel.rows(listOf(time), emptyList(), listOf(UsageDayEntity("insta", "2026-12-19", ms), UsageDayEntity("x", "2026-12-19", 9_000_000))).single()
        assertEquals(12, row(18 * 60_000L).timeLeft)
        assertEquals(0, row(29 * 60_000L + 30_000).timeLeft)
        assertEquals(null, row(0).freeLeft)
        assertEquals(null, HomeModel.rows(listOf(insta), emptyList()).single().timeLeft)
    }

    @Test fun `오늘 하루 쉬기는 다음 하루 시작까지`() {
        val seoul = TimeZone.getTimeZone("Asia/Seoul")
        val now = 1_797_627_600_000L // 2026-12-19 06:00 서울
        val until = PauseOptions.nextDayStart(now, 240, seoul)
        assertEquals(1_797_706_800_000L, until) // 2026-12-20 04:00 서울
    }

    @Test fun `15분과 1시간 쉬기는 정한 시간에서 1ms도 어긋나지 않아요`() {
        for ((option, ms) in listOf(PauseOptions.MIN_15 to 900_000L, PauseOptions.HOUR_1 to 3_600_000L)) {
            val p = PauseOptions.state(option, nowWall = 5_000, nowElapsed = 70_000, dayStartMin = 240, zone = TimeZone.getTimeZone("UTC"))
            assertEquals(ms, p.leftMs(5_000, 70_000))
            assertTrue(p.isActive(5_000 + ms - 1, 70_000 + ms - 1))
            assertEquals(1L, p.leftMs(5_000 + ms - 1, 70_000 + ms - 1))
            assertTrue(!p.isActive(5_000 + ms, 70_000 + ms))
            assertEquals(0L, p.leftMs(5_000 + ms, 70_000 + ms))
        }
    }

    @Test fun `쉬는 중에 연 시도는 그때의 쉬기와 이어져요`() {
        val early = SnoozeEntity("1", startedAt = 100, dayKey = "2026-12-19", option = "1h", until = 1_000, endedAt = 300)
        val late = SnoozeEntity("2", startedAt = 500, dayKey = "2026-12-19", option = "15m", until = 900)
        val all = listOf(late, early)
        fun of(at: Long, outcome: String = "PAUSED_OPEN") = HomeModel.snoozeOf(a("insta", outcome).copy(startedAt = at), all)?.id
        assertEquals("1", of(100))
        assertEquals("다시 켠 뒤에는 이어지지 않아요", null, of(300))
        assertEquals("2", of(899))
        assertEquals(null, of(900))
        assertEquals("쉬는 중에 연 것만 이어요", null, of(600, "PASSED"))
    }

    @Test fun `쉬기는 경과 시간이 되돌아가면 끝나요`() {
        val p = PauseOptions.state(PauseOptions.HOUR_1, nowWall = 0, nowElapsed = 100_000, dayStartMin = 240, zone = TimeZone.getTimeZone("UTC"))
        assertTrue(p.isActive(wallMs = 10, elapsedMs = 200_000))
        assertTrue(!p.isActive(wallMs = 10, elapsedMs = 5_000))
    }
}
