package app.mumchit.core.data

/**
 * 시도 결과를 세는 기준. 시도 = 참음 + 열림이에요. 홈, 기록, 앱별 기록, 멈칫 화면이 모두 이 기준을 써요.
 * 멈칫 화면에서 고르지 않고 나간 것(LEFT)과 아직 고르지 않은 것(PENDING)은 기록에 남기지만 세지 않아요.
 */
object Outcomes {
    /** 열림. 도전 횟수(기능 명세 7장)도 같은 기준이에요. */
    val OPENED = setOf("PASSED", "FREE_OPEN", "EMERGENCY", "PAUSED_OPEN", "UNLOCKED_OPEN", "OUTSIDE_WINDOW")

    /** 참음 */
    const val GAVE_UP = "GAVE_UP"

    /** 시도 */
    val COUNTED = OPENED + GAVE_UP
}
