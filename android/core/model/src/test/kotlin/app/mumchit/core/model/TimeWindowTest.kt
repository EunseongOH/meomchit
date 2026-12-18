package app.mumchit.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeWindowTest {
    private val weekdayNight = TimeWindow(TimeWindow.WEEKDAYS, 22 * 60, 7 * 60)

    @Test fun `평일 밤은 다음 날 아침까지`() {
        assertTrue(weekdayNight.covers(5, 23 * 60)) // 금 23시
        assertTrue(weekdayNight.covers(6, 6 * 60)) // 토 6시(금요일 밤에 시작)
        assertFalse(weekdayNight.covers(6, 23 * 60)) // 토 23시
        assertFalse(weekdayNight.covers(1, 6 * 60)) // 월 6시(일요일 밤은 아님)
        assertFalse(weekdayNight.covers(3, 12 * 60))
    }

    @Test fun `하루 종일`() {
        val weekend = TimeWindow(TimeWindow.WEEKEND, 0, 0)
        assertTrue(weekend.covers(7, 0))
        assertTrue(weekend.covers(6, 1439))
        assertFalse(weekend.covers(1, 600))
    }

    @Test fun `낮 시간대`() {
        val w = TimeWindow(TimeWindow.EVERY_DAY, 9 * 60, 18 * 60)
        assertTrue(w.covers(2, 9 * 60))
        assertFalse(w.covers(2, 18 * 60))
    }
}
