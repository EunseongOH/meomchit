package app.mumchit.engine

import app.mumchit.engine.ForegroundTracker.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundTrackerTest {
    private val left = mutableListOf<String>()
    private val t = ForegroundTracker(onLeft = { left += it })

    private fun openFree(at: Long = 0) {
        assertEquals(Action.JUDGE, t.onEvent(APP, at))
        t.onAllowed(APP, Outcome.FREE_OPEN, passUntil = null)
    }

    @Test fun `그냥 연 앱 안에서 화면이 바뀌어도 다시 세지 않아요`() {
        openFree()
        listOf(2_000L, 60_000L, 3_600_000L).forEach { assertEquals(Action.IGNORE, t.onEvent(APP, it)) }
        assertTrue(left.isEmpty())
    }

    @Test fun `다른 앱에 다녀오면 새로 연 것이에요`() {
        openFree()
        assertEquals(Action.JUDGE, t.onEvent(HOME, 5_000))
        assertEquals(listOf(APP), left)
        assertEquals(Action.JUDGE, t.onEvent(APP, 5_200))
    }

    @Test fun `급한 일로 연 직후에 멈칫 화면이 또 뜨지 않아요`() {
        assertEquals(Action.JUDGE, t.onEvent(APP, 0))
        t.onInterventionShown(APP)
        t.onOpenedByUser(APP, passUntil = null)
        t.onInterventionHidden(APP, 0)
        assertEquals(Action.IGNORE, t.onEvent(APP, 10_000))
        assertEquals(Action.IGNORE, t.onEvent(APP, 900_000))
    }

    @Test fun `그냥 쓰던 중 정한 시간이 되면 끝나요`() {
        openFree()
        assertEquals(APP, t.using)
        assertEquals(Action.TIME_UP, t.onLimitReached(APP))
        assertEquals(null, t.using)
        assertEquals(Action.IGNORE, t.onLimitReached(APP))
    }

    @Test fun `통과하거나 급한 일로 연 동안에는 정한 시간이 지나도 끝나지 않아요`() {
        t.onEvent(APP, 0)
        t.onOpenedByUser(APP, passUntil = 300_000)
        assertEquals(APP, t.using)
        assertEquals(Action.IGNORE, t.onLimitReached(APP))
        t.onOpenedByUser(APP, passUntil = null)
        assertEquals(Action.IGNORE, t.onLimitReached(APP))
    }

    @Test fun `봐주기로 돌아와도 정한 시간은 이어져요`() {
        openFree()
        t.onEvent(HOME, 5_000)
        assertEquals(null, t.using)
        assertEquals(Action.JUDGE, t.onEvent(APP, 7_000))
        t.onAllowed(APP, reason = null, passUntil = null)
        assertEquals(Action.TIME_UP, t.onLimitReached(APP))
    }

    @Test fun `휴대폰 설정이 앞에 있는 동안은 시간을 재지 않아요`() {
        openFree()
        t.onAway()
        assertEquals(null, t.using)
        assertEquals(Action.IGNORE, t.onEvent(APP, 9_000))
        assertEquals(APP, t.using)
    }

    private fun giveUp(hiddenAt: Long) {
        assertEquals(Action.JUDGE, t.onEvent(APP, 0))
        t.onInterventionShown(APP)
        t.onGoingHome(APP)
        t.onInterventionHidden(APP, hiddenAt)
    }

    @Test fun `그만두고 홈으로 가는 사이에 앱이 신호를 보내도 새로 세지 않아요`() {
        giveUp(hiddenAt = 5_000)
        assertEquals(Action.IGNORE, t.onEvent(APP, 5_100))
        assertEquals(Action.JUDGE, t.onEvent(HOME, 5_300))
        assertEquals(Action.IGNORE, t.onEvent(APP, 5_600))
        assertFalse(t.stillInFront(APP))
    }

    @Test fun `그만둔 뒤 홈에서 다시 열면 새로 판정해요`() {
        giveUp(hiddenAt = 5_000)
        t.onEvent(HOME, 5_300)
        assertEquals(Action.JUDGE, t.onEvent(APP, 6_100))
    }

    @Test fun `그만뒀는데 홈이 나오지 않으면 다시 판정해요`() {
        giveUp(hiddenAt = 5_000)
        assertEquals(Action.IGNORE, t.onEvent(APP, 5_100))
        assertTrue(t.stillInFront(APP))
        assertEquals(Action.JUDGE, t.onEvent(APP, 6_000))
    }

    @Test fun `멈칫 화면 뒤에서 앱이 화면을 바꿔도 다시 판정하지 않아요`() {
        t.onEvent(APP, 0)
        t.onInterventionShown(APP)
        assertEquals(Action.IGNORE, t.onEvent(APP, 3_000))
    }

    @Test fun `고르지 않고 멈칫 화면이 물러나면 바로 다시 판정해요`() {
        t.onEvent(APP, 0)
        t.onInterventionShown(APP)
        t.onInterventionHidden(APP, 0)
        assertEquals(Action.JUDGE, t.onEvent(APP, 500))
    }

    @Test fun `통과 시간이 끝나면 쓰는 중에도 시간 끝이에요`() {
        t.onEvent(APP, 0)
        t.onOpenedByUser(APP, passUntil = 300_000)
        assertEquals(Action.IGNORE, t.onEvent(APP, 299_000))
        assertEquals(Action.IGNORE, t.onPassTimer(APP, 299_000))
        assertEquals(Action.TIME_UP, t.onPassTimer(APP, 300_500))
        // 예약이 늦게 와도 한 번만 띄워요.
        assertEquals(Action.IGNORE, t.onPassTimer(APP, 300_600))
    }

    @Test fun `예약이 늦어도 앱 신호로 시간 끝을 알아요`() {
        t.onEvent(APP, 0)
        t.onOpenedByUser(APP, passUntil = 300_000)
        assertEquals(Action.TIME_UP, t.onEvent(APP, 400_000))
    }

    @Test fun `통과 시간이 끝난 뒤 봐주기로 돌아와도 시간이 늘지 않아요`() {
        t.onEvent(APP, 0)
        t.onOpenedByUser(APP, passUntil = 300_000)
        t.onEvent(HOME, 290_000)
        t.onEvent(APP, 310_000)
        t.onAllowed(APP, reason = null, passUntil = null)
        assertEquals(Action.TIME_UP, t.onEvent(APP, 320_000))
    }

    @Test fun `잠시 쉬기로 연 앱은 쉬기가 끝났는지만 다시 봐요`() {
        t.onEvent(APP, 0)
        t.onAllowed(APP, Outcome.PAUSED_OPEN, passUntil = null)
        assertEquals(Action.RECHECK, t.onEvent(APP, 5_000))
        assertTrue(t.stillAllowed(APP, Decision.Allow(Outcome.PAUSED_OPEN)))
        assertFalse(t.stillAllowed(APP, Decision.Intervene(Method.TYPING)))
        assertFalse(t.stillAllowed(APP, Decision.Allow(Outcome.FREE_OPEN)))
        // 나갔다가 봐주기로 돌아와도 이유는 그대로예요.
        t.onEvent(HOME, 6_000)
        t.onEvent(APP, 7_000)
        t.onAllowed(APP, reason = null, passUntil = null)
        assertEquals(Action.RECHECK, t.onEvent(APP, 20_000))
    }

    @Test fun `화면을 끄면 나간 것으로 봐요`() {
        openFree()
        t.onScreenOff()
        assertEquals(listOf(APP), left)
        assertEquals(Action.JUDGE, t.onEvent(APP, 500))
    }

    @Test fun `앱을 열 때 잇달아 오는 신호는 한 번으로 봐요`() {
        assertEquals(Action.JUDGE, t.onEvent(APP, 0))
        assertEquals(Action.IGNORE, t.onEvent(APP, 400))
    }

    @Test fun `앱이 켜지며 멈칫 화면을 덮으면 나올 때까지 다시 띄워요`() {
        t.onEvent(APP, 0)
        t.onInterventionRequested(APP)
        // 앱의 두 번째 화면 신호는 1초가 지나서 와도 새 시도가 아니에요.
        assertEquals(Action.IGNORE, t.onEvent(APP, 800))
        assertEquals(Action.IGNORE, t.onEvent(APP, 1_500))
        assertTrue(t.shouldShowAgain(APP))
        t.onInterventionShown(APP)
        assertFalse(t.shouldShowAgain(APP))
    }

    @Test fun `멈칫 화면이 나오기 전에 나가면 다시 띄우지 않아요`() {
        t.onEvent(APP, 0)
        t.onInterventionRequested(APP)
        t.onEvent(HOME, 300)
        assertFalse(t.shouldShowAgain(APP))
        t.onEvent(APP, 2_000)
        t.onInterventionRequested(APP)
        t.onScreenOff()
        assertFalse(t.shouldShowAgain(APP))
        // 판정하는 사이에 나갔을 때도요.
        t.onEvent(HOME, 5_000)
        t.onInterventionRequested(APP)
        assertFalse(t.shouldShowAgain(APP))
    }

    @Test fun `끝내 못 띄우면 그만하고 다음 신호에서 다시 판정해요`() {
        t.onEvent(APP, 0)
        t.onInterventionRequested(APP)
        repeat(ForegroundTracker.MAX_SHOW_RETRIES) { assertTrue(t.shouldShowAgain(APP)) }
        assertFalse(t.shouldShowAgain(APP))
        assertEquals(Action.JUDGE, t.onEvent(APP, 4_300))
    }

    private companion object {
        const val APP = "com.example.app"
        const val HOME = "com.example.launcher"
    }
}
