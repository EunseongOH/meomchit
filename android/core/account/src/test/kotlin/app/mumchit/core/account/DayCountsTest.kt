package app.mumchit.core.account

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
