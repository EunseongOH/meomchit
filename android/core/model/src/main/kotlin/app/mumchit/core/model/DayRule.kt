package app.mumchit.core.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.time.Instant

/**
 * 하루가 언제 바뀌는지. 홈과 기록은 이용자의 설정을, 같이하는 도전은 도전마다 정해진 시각을 써요.
 */
data class DayRule(val zone: TimeZone, val startMin: Int) {
    fun dayOf(at: Instant): LocalDate = dayKey(at, zone, startMin)

    /** [at] 다음에 하루가 새로 시작되는 시각 */
    fun nextStart(at: Instant): Instant =
        dayOf(at).plus(DatePeriod(days = 1)).atTime(LocalTime(startMin / 60, startMin % 60)).toInstant(zone)
}
