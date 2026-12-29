package app.mumchit.core.account

/** 도전에서 한 사람의 순위. 같은 값이면 같은 순위예요. */
data class Standing(val member: Member, val rank: Int)

val Challenge.byGoal: Boolean get() = criterion == "goal_days"

/** 겨루는 값: 덜 연 사람은 연 횟수, 목표 지킨 날은 지킨 날 수 */
fun Challenge.points(m: Member): Int = if (byGoal) m.days.values.count { it <= (m.goal ?: 0) } else m.total

/** [a]가 [b]보다 얼마나 앞섰는지. 연 횟수는 적을수록, 지킨 날은 많을수록 앞서요. 뒤지면 음수예요. */
fun Challenge.lead(a: Member, b: Member): Int = if (byGoal) points(a) - points(b) else points(b) - points(a)

/**
 * 참여한 사람을 순위대로. 끝난 도전은 서버가 정한 순위를 따르고, 진행 중이면 지금 값으로 매겨요.
 * 그만둔 사람은 맨 뒤예요. 순위가 같으면 나를 먼저 보여줘요.
 */
fun Challenge.standings(myId: String): List<Standing> {
    fun value(m: Member) = if (byGoal) -points(m) else points(m)
    val on = joined.filter { !it.forfeited }
    val ranks = joined.associateWith { m ->
        when {
            status == "finished" -> m.rank ?: joined.size
            m.forfeited -> on.size + 1
            else -> 1 + on.count { value(it) < value(m) }
        }
    }
    return joined.sortedWith(compareBy({ ranks.getValue(it) }, { it.userId != myId }, { it.nickname })).map { Standing(it, ranks.getValue(it)) }
}
