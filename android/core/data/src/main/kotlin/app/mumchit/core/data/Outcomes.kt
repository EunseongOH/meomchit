package app.mumchit.core.data

/** 시도 결과 중 "연 것". 기록 화면과 도전 횟수(기능 명세 7장)가 같은 기준을 써요. */
object Outcomes {
    val OPENED = setOf("PASSED", "FREE_OPEN", "EMERGENCY", "PAUSED_OPEN", "UNLOCKED_OPEN", "OUTSIDE_WINDOW")
}
