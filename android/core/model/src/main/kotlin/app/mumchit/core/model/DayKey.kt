package app.mumchit.core.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes

/**
 * 하루 시작 시간을 반영한 날짜 키. 개발 스펙 5.3.
 * 하루 시작이 오전 4시(240분)면 12월 19일 오전 3시는 12월 18일이에요.
 */
fun dayKey(at: Instant, zone: TimeZone, dayStartMin: Int): LocalDate {
    require(dayStartMin in 0..1439) { "dayStartMin must be within a day" }
    return (at - dayStartMin.minutes).toLocalDateTime(zone).date
}
