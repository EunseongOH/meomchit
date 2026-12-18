package app.mumchit.engine

import app.mumchit.core.data.RestrictedAppEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotStateTest {
    private val insta = RestrictedAppEntity(pkg = "insta", label = "인스타그램", freeN = 2, reentrySec = 60)
    private fun state(
        counts: Map<Pair<String, Outcome>, Int> = emptyMap(),
        session: SnapshotState.Session = SnapshotState.Session(),
        app: RestrictedAppEntity = insta,
    ) = SnapshotState(mapOf(app.pkg to app), counts, session)

    private fun at(elapsed: Long) = Now(wallMs = 0, elapsedMs = elapsed)

    @Test fun `그냥 열기는 오늘 쓴 만큼 줄어요`() {
        assertEquals(2, state().freeOpensLeft("insta", at(0)))
        assertEquals(0, state(counts = mapOf(("insta" to Outcome.FREE_OPEN) to 2)).freeOpensLeft("insta", at(0)))
    }

    @Test fun `열 때마다 규칙이면 그냥 열기가 없어요`() {
        val every = insta.copy(rule = RestrictedAppEntity.RULE_EVERY)
        assertEquals(0, state(app = every).freeOpensLeft("insta", at(0)))
    }

    @Test fun `나간 뒤 봐주기 시간 안에만 다시 열려요`() {
        val s = state(session = SnapshotState.Session(leftAt = mapOf("insta" to 1_000L)))
        assertTrue(s.withinReentryGrace("insta", at(30_000)))
        assertFalse(s.withinReentryGrace("insta", at(62_000)))
    }

    @Test fun `재부팅해서 시계가 되돌아가면 봐주기가 끝나요`() {
        val s = state(session = SnapshotState.Session(leftAt = mapOf("insta" to 500_000L)))
        assertFalse(s.withinReentryGrace("insta", at(10_000)))
    }

    @Test fun `통과 시간은 elapsedRealtime으로 재요`() {
        val s = state(session = SnapshotState.Session(passUntil = mapOf("insta" to 60_000L)))
        assertTrue(s.passActive("insta", at(59_000)))
        assertFalse(s.passActive("insta", at(60_000)))
    }

    @Test fun `꺼둔 앱은 제한 앱이 아니에요`() {
        assertFalse(state(app = insta.copy(enabled = false)).isRestricted("insta"))
    }

    @Test fun `번갈아 방식은 멈칫 화면을 본 횟수로 정해요`() {
        val both = insta.copy(method = RestrictedAppEntity.METHOD_BOTH)
        assertEquals(Method.TYPING, state(app = both).methodFor("insta", at(0)))
        assertEquals(Method.MEDITATION, state(app = both, counts = mapOf(("insta" to Outcome.PASSED) to 1)).methodFor("insta", at(0)))
    }
}
