package app.mumchit.core.data

/**
 * 시도 결과를 세는 기준. 시도 = 참음 + 열림이에요. 홈, 기록, 앱별 기록, 멈칫 화면이 모두 이 기준을 써요.
 * 멈칫 화면에서 고르지 않고 나간 것(LEFT)은 [AWAY_MS] 동안 그 앱을 다시 열지 않으면 참음(STAYED_AWAY)이 돼요.
 * 그 전에 다시 열었거나 아직 고르지 않은 것(PENDING)은 기록에 남기지만 세지 않아요.
 */
object Outcomes {
    /** 열림. 도전 횟수(기능 명세 7장)도 같은 기준이에요. */
    val OPENED = setOf("PASSED", "FREE_OPEN", "EMERGENCY", "PAUSED_OPEN", "UNLOCKED_OPEN", "OUTSIDE_WINDOW")

    /** 참음: 참기를 눌렀거나, 멈칫 화면에서 나간 뒤 다시 열지 않았어요. */
    val GAVE_UP = setOf("GAVE_UP", "STAYED_AWAY")

    /** 시도 */
    val COUNTED = OPENED + GAVE_UP

    /** 나간 뒤 이만큼 다시 열지 않으면 참은 것으로 봐요. */
    const val AWAY_MS = 60_000L
}
