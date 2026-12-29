package app.mumchit.core.data

/** "정한 시간이 지나면" 규칙의 선택지와 분 계산. 쓴 시간은 내리고 남은 시간은 올려서, 둘을 더하면 늘 정한 시간이에요. */
object TimeLimit {
    /** 하루에 그냥 쓸 시간(분)의 범위와 간격 */
    const val MIN_MIN = 10
    const val MAX_MIN = 180
    const val STEP_MIN = 10
    const val DEFAULT_MIN = 30

    const val MINUTE_MS = 60_000L

    fun usedMin(usedMs: Long): Int = (usedMs / MINUTE_MS).toInt()
    fun leftMin(leftMs: Long): Int = ((leftMs.coerceAtLeast(0) + MINUTE_MS - 1) / MINUTE_MS).toInt()
    fun leftMs(limitMin: Int, usedMs: Long): Long = (limitMin * MINUTE_MS - usedMs).coerceAtLeast(0)

    /** 새로 열 때 그냥 열어 줄 만큼 남았는지. 1분도 안 남았으면 열자마자 화면이 바뀌지 않게 다 쓴 것으로 봐요. */
    fun canOpen(leftMs: Long): Boolean = leftMs >= MINUTE_MS
}
