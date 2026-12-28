package app.mumchit.core.account

import app.mumchit.core.model.DayRule
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class DayCountsTest {
    private fun d(day: Int) = LocalDate(2026, 12, day)

    @Test fun `설치한 뒤의 날은 열지 않았어도 0번으로 올려요`() {
        assertEquals(listOf(d(20) to 3, d(21) to 0, d(22) to 1),
            DayCounts.toUpload(d(20), d(22), installed = d(1), opens = mapOf("2026-12-20" to 3, "2026-12-22" to 1)))
    }

    @Test fun `설치하기 전 날은 기록이 없으면 올리지 않아요`() {
        assertEquals(listOf(d(22) to 1), DayCounts.toUpload(d(20), d(22), installed = d(22), opens = mapOf("2026-12-22" to 1)))
    }

    @Test fun `백업에서 불러온 날은 설치하기 전이어도 올려요`() {
        assertEquals(listOf(d(20) to 4, d(22) to 0), DayCounts.toUpload(d(20), d(22), installed = d(22), opens = mapOf("2026-12-20" to 4)))
    }

    @Test fun `도전 횟수는 내 설정이 아니라 도전의 하루로 나눠요`() {
        val seoul = TimeZone.of("Asia/Seoul")
        val opened = listOf("2026-12-20T14:30:00Z", "2026-12-20T15:30:00Z", "2026-12-20T18:30:00Z", "2026-12-20T19:30:00Z").map(Instant::parse)
        assertEquals(mapOf("2026-12-20" to 1, "2026-12-21" to 3), DayCounts.byDay(opened, DayRule(seoul, 0)))
        assertEquals(mapOf("2026-12-20" to 3, "2026-12-21" to 1), DayCounts.byDay(opened, DayRule(seoul, 240)))
    }

    @Test fun `다른 시간대에 있어도 도전의 하루가 같은 순간에 바뀌어요`() {
        val rule = DayRule(TimeZone.of("Asia/Seoul"), 240)
        assertEquals(Instant.parse("2026-12-20T19:00:00Z"), rule.nextStart(Instant.parse("2026-12-20T18:59:00Z")))
        assertEquals(Instant.parse("2026-12-21T19:00:00Z"), rule.nextStart(Instant.parse("2026-12-20T19:00:00Z")))
    }
}
