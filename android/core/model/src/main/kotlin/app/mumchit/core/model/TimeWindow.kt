package app.mumchit.core.model

/**
 * 적용 시간대 하나. days는 월요일이 1번 비트(1), 일요일이 7번 비트(64)예요.
 * 끝이 시작보다 이르면 다음 날 아침까지 이어져요. 요일은 시작하는 날 기준이에요.
 * 시작과 끝이 같으면 하루 종일이에요.
 */
data class TimeWindow(val days: Int, val startMin: Int, val endMin: Int) {

    fun hasDay(isoDay: Int) = days and (1 shl (isoDay - 1)) != 0

    val overnight: Boolean get() = endMin < startMin
    val allDay: Boolean get() = startMin == endMin

    /** isoDay: 월 1 ~ 일 7, minute: 0 ~ 1439 */
    fun covers(isoDay: Int, minute: Int): Boolean = when {
        allDay -> hasDay(isoDay)
        !overnight -> hasDay(isoDay) && minute >= startMin && minute < endMin
        else -> (hasDay(isoDay) && minute >= startMin) || (hasDay(prev(isoDay)) && minute < endMin)
    }

    companion object {
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
        const val EVERY_DAY = 0b1111111
        fun prev(isoDay: Int) = if (isoDay == 1) 7 else isoDay - 1

        /** 겹치면 하나로 합쳐서 적용해요: 하나라도 덮으면 시간대 안이에요. */
        fun anyCovers(list: List<TimeWindow>, isoDay: Int, minute: Int) = list.any { it.covers(isoDay, minute) }
    }
}
