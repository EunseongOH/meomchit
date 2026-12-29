package app.mumchit.feature.home

import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.Outcomes
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SnoozeEntity
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.data.UsageDayEntity

/** 홈 화면 숫자 계산. 순수 함수라 테스트해요. */
object HomeModel {
    /** 시도 = 참음 + 열림([Outcomes]) */
    data class Totals(val attempts: Int, val gaveUp: Int, val opened: Int)

    data class AppRow(
        val app: RestrictedAppEntity,
        val counts: Totals,
        /** 그냥 열기 규칙일 때 남은 횟수, 아니면 null */
        val freeLeft: Int?,
        /** 시간 규칙일 때 그냥 쓸 수 있는 남은 시간(분), 아니면 null */
        val timeLeft: Int? = null,
    )

    fun totals(attempts: List<AttemptEntity>) = Totals(
        attempts = attempts.count { it.outcome in Outcomes.COUNTED },
        gaveUp = attempts.count { it.outcome == Outcomes.GAVE_UP },
        opened = attempts.count { it.outcome in Outcomes.OPENED },
    )

    fun rows(apps: List<RestrictedAppEntity>, attempts: List<AttemptEntity>, usage: List<UsageDayEntity> = emptyList()): List<AppRow> {
        val byPkg = attempts.groupBy { it.pkg }
        return apps.filter { it.enabled }.map { a ->
            val list = byPkg[a.pkg].orEmpty()
            val free = list.count { it.outcome == "FREE_OPEN" }
            AppRow(
                app = a,
                counts = totals(list),
                freeLeft = if (a.rule == RestrictedAppEntity.RULE_N_FREE) (a.freeN - free).coerceAtLeast(0) else null,
                timeLeft = if (a.rule == RestrictedAppEntity.RULE_TIME) {
                    val left = TimeLimit.leftMs(a.timeMin, usage.filter { it.pkg == a.pkg }.sumOf { it.ms })
                    if (TimeLimit.canOpen(left)) TimeLimit.leftMin(left) else 0
                } else null,
            )
        }
    }

    /** 쉬는 중에 연 시도가 어느 쉬기 동안이었는지 */
    fun snoozeOf(attempt: AttemptEntity, snoozes: List<SnoozeEntity>): SnoozeEntity? =
        if (attempt.outcome != "PAUSED_OPEN") null
        else snoozes.firstOrNull { attempt.startedAt >= it.startedAt && attempt.startedAt < (it.endedAt ?: it.until) }

    /** 쉼이 말풍선. 오늘 참은 횟수에 따라 바뀌어요. */
    fun bubble(t: Totals): Bubble = when {
        t.attempts == 0 -> Bubble.FIRST
        t.gaveUp >= 3 -> Bubble.GREAT
        t.gaveUp >= 1 -> Bubble.GOOD
        else -> Bubble.WATCHING
    }

    enum class Bubble { FIRST, GREAT, GOOD, WATCHING }
}
