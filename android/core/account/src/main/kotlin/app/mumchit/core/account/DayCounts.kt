package app.mumchit.core.account

import app.mumchit.core.model.DayRule
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.time.Instant

/** 도전에 올릴 하루 횟수 고르기 */
object DayCounts {
    /** 연 시각들을 [rule]의 하루로 나눠서 날짜 키마다 세요. */
    fun byDay(opened: List<Instant>, rule: DayRule): Map<String, Int> = opened.groupingBy { rule.dayOf(it).toString() }.eachCount()

    /**
     * [first]부터 [last]까지의 날과 연 횟수. 이 휴대폰에 멈칫을 설치하기 전 날은 기록이 있을 때만 올려요.
     * 기록이 없는 것과 한 번도 열지 않은 것은 달라서, 새 휴대폰이 지난 날을 0번으로 올리면 안 돼요.
     */
    fun toUpload(first: LocalDate, last: LocalDate, installed: LocalDate, opens: Map<String, Int>): List<Pair<LocalDate, Int>> =
        generateSequence(first) { it.plus(DatePeriod(days = 1)) }
            .takeWhile { it <= last }
            .filter { it >= installed || it.toString() in opens }
            .map { it to (opens[it.toString()] ?: 0) }
            .toList()
}
