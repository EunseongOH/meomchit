package app.mumchit.core.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleDiffTest {
    private val base = RestrictedAppEntity(pkg = "a", label = "A", rule = RestrictedAppEntity.RULE_EVERY, addedAt = 0)

    @Test fun `열 때마다에서 그냥 열기로 바꾸면 느슨해져요`() {
        assertTrue(RuleDiff.isLooser(base, base.copy(rule = RestrictedAppEntity.RULE_N_FREE)))
    }

    @Test fun `그냥 열기 횟수를 줄이면 엄해져요`() {
        val n = base.copy(rule = RestrictedAppEntity.RULE_N_FREE, freeN = 3)
        assertFalse(RuleDiff.isLooser(n, n.copy(freeN = 2)))
        assertFalse(RuleDiff.isLooser(n, base))
        assertTrue(RuleDiff.isLooser(n, n.copy(freeN = 4)))
    }

    @Test fun `시간을 늘리거나 횟수와 시간을 서로 바꾸면 느슨해져요`() {
        val count = base.copy(rule = RestrictedAppEntity.RULE_N_FREE, freeN = 3)
        val time = base.copy(rule = RestrictedAppEntity.RULE_TIME, timeMin = 30)
        assertTrue(RuleDiff.isLooser(time, time.copy(timeMin = 40)))
        assertFalse(RuleDiff.isLooser(time, time.copy(timeMin = 20)))
        assertTrue(RuleDiff.isLooser(base, time))
        assertFalse(RuleDiff.isLooser(time, base))
        assertTrue(RuleDiff.isLooser(count, time))
        assertTrue(RuleDiff.isLooser(time, count))
    }

    @Test fun `봐주기와 시간대`() {
        assertTrue(RuleDiff.isLooser(base, base.copy(reentrySec = 300)))
        assertTrue(RuleDiff.isLooser(base, base.copy(windowMode = RestrictedAppEntity.WINDOW_WINDOWS)))
        assertFalse(RuleDiff.isLooser(base.copy(windowMode = RestrictedAppEntity.WINDOW_WINDOWS), base))
    }
}
