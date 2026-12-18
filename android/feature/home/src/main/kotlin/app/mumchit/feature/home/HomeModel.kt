package app.mumchit.feature.home

import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.RestrictedAppEntity

/** 홈 화면 숫자 계산. 순수 함수라 테스트해요. */
object HomeModel {
    private val OPENED = setOf("PASSED", "FREE_OPEN", "EMERGENCY", "PAUSED_OPEN", "UNLOCKED_OPEN", "OUTSIDE_WINDOW")

    data class Totals(val attempts: Int, val gaveUp: Int, val opened: Int)

    data class AppRow(
        val app: RestrictedAppEntity,
        val opened: Int,
        val gaveUp: Int,
        /** 그냥 열기 규칙일 때 남은 횟수, 아니면 null */
        val freeLeft: Int?,
    )

    fun totals(attempts: List<AttemptEntity>) = Totals(
        attempts = attempts.count { it.outcome != "PENDING" },
        gaveUp = attempts.count { it.outcome == "GAVE_UP" },
        opened = attempts.count { it.outcome in OPENED },
    )

    fun rows(apps: List<RestrictedAppEntity>, attempts: List<AttemptEntity>): List<AppRow> {
        val byPkg = attempts.groupBy { it.pkg }
        return apps.filter { it.enabled }.map { a ->
            val list = byPkg[a.pkg].orEmpty()
            val free = list.count { it.outcome == "FREE_OPEN" }
            AppRow(
                app = a,
                opened = list.count { it.outcome in OPENED },
                gaveUp = list.count { it.outcome == "GAVE_UP" },
                freeLeft = if (a.rule == RestrictedAppEntity.RULE_N_FREE) (a.freeN - free).coerceAtLeast(0) else null,
            )
        }
    }

    /** 쉼이 말풍선. 오늘 참은 횟수에 따라 바뀌어요. */
    fun bubble(t: Totals): Bubble = when {
        t.attempts == 0 -> Bubble.FIRST
        t.gaveUp >= 3 -> Bubble.GREAT
        t.gaveUp >= 1 -> Bubble.GOOD
        else -> Bubble.WATCHING
    }

    enum class Bubble { FIRST, GREAT, GOOD, WATCHING }
}
