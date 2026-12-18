package app.mumchit.core.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class DayKeyTest {
    private val seoul = TimeZone.of("Asia/Seoul")

    @Test fun `오전 4시 전은 전날이에요`() {
        val at = Instant.parse("2026-12-18T18:00:00Z") // 서울 12월 19일 03:00
        assertEquals(LocalDate(2026, 12, 18), dayKey(at, seoul, 240))
    }

    @Test fun `오전 4시부터는 그날이에요`() {
        val at = Instant.parse("2026-12-18T19:00:00Z") // 서울 12월 19일 04:00
        assertEquals(LocalDate(2026, 12, 19), dayKey(at, seoul, 240))
    }

    @Test fun `자정 시작이면 달력 날짜와 같아요`() {
        val at = Instant.parse("2026-12-18T15:00:00Z") // 서울 12월 19일 00:00
        assertEquals(LocalDate(2026, 12, 19), dayKey(at, seoul, 0))
    }
}
