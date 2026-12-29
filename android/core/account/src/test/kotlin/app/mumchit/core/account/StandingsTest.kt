package app.mumchit.core.account

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class StandingsTest {
    private fun member(id: String, vararg opens: Int, goal: Int? = null, forfeited: Boolean = false, rank: Int? = null, accept: String = "accepted") =
        Member(id, id, "app", "app", goal, accept, forfeited, rank, null, opens.withIndex().associate { (i, n) -> "2026-01-0${i + 1}" to n })

    private fun challenge(criterion: String, status: String, vararg m: Member) =
        Challenge("c", "group", "me", 7, criterion, null, status, false, null, null, Instant.fromEpochMilliseconds(0), m.toList())

    private fun Challenge.line() = standings("me").map { it.member.userId to it.rank }

    @Test fun `적게 연 사람이 앞이고 같은 값은 같은 순위`() {
        val c = challenge("fewer_opens", "active", member("a", 3, 1), member("me", 2, 2), member("b", 1), member("c", 9), member("no", 0, accept = "declined"))
        assertEquals(listOf("b" to 1, "me" to 2, "a" to 2, "c" to 4), c.line())
    }

    @Test fun `목표 지킨 날은 많을수록 앞`() {
        val c = challenge("goal_days", "active", member("a", 5, 5, goal = 1), member("me", 1, 5, goal = 1), member("b", 9, 9, goal = 9))
        assertEquals(listOf("b" to 1, "me" to 2, "a" to 3), c.line())
        assertEquals(-1, c.lead(c.me("me")!!, c.me("b")!!))
    }

    @Test fun `그만둔 사람은 덜 열었어도 맨 뒤`() {
        val c = challenge("fewer_opens", "active", member("a", 0, forfeited = true), member("me", 5), member("b", 7))
        assertEquals(listOf("me" to 1, "b" to 2, "a" to 3), c.line())
        assertEquals(2, c.lead(c.me("me")!!, c.me("b")!!))
    }

    @Test fun `끝난 도전은 서버 순위를 따라요`() {
        val c = challenge("fewer_opens", "finished", member("me", 1, rank = 2), member("a", 5, rank = 1))
        assertEquals(listOf("a" to 1, "me" to 2), c.line())
    }
}
