package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class DecideTest {
    private val now = Now(wallMs = 0, elapsedMs = 0)

    private open class Fake(
        val restricted: Boolean = true,
        val challenge: Boolean = false,
        val grace: Boolean = false,
        val pass: Boolean = false,
        val outside: Boolean = false,
        val pause: Boolean = false,
        val unlock: Boolean = false,
        val free: Int = 0,
        val time: Boolean = false,
    ) : EngineState {
        override fun isRestricted(pkg: String) = restricted
        override fun isChallengeApp(pkg: String) = challenge
        override fun withinReentryGrace(pkg: String, now: Now) = grace
        override fun passActive(pkg: String, now: Now) = pass
        override fun outsideWindow(pkg: String, now: Now) = outside
        override fun pauseActive(pkg: String, now: Now) = pause
        override fun unlockActive(pkg: String, now: Now) = unlock
        override fun freeOpensLeft(pkg: String, now: Now) = free
        override fun freeTimeLeft(pkg: String) = time
        override fun methodFor(pkg: String, now: Now) = Method.TYPING
    }

    @Test fun `제한 앱이 아니면 무시`() =
        assertEquals(Decision.Ignore, decide("x", now, Fake(restricted = false)))

    @Test fun `봐주기 시간 안이면 세지 않고 열어요`() =
        assertEquals(Decision.Allow(null), decide("x", now, Fake(grace = true, free = 0)))

    @Test fun `도전 앱은 시간대 밖이어도 멈칫`() =
        assertEquals(Decision.Intervene(Method.TYPING), decide("x", now, Fake(challenge = true, outside = true)))

    @Test fun `도전 앱이 아니면 시간대 밖은 그냥 열림`() =
        assertEquals(Decision.Allow(Outcome.OUTSIDE_WINDOW), decide("x", now, Fake(outside = true)))

    @Test fun `그냥 열기 남은 횟수가 있으면 열고 알려요`() =
        assertEquals(Decision.Allow(Outcome.FREE_OPEN, toast = true), decide("x", now, Fake(free = 2)))

    @Test fun `그냥 쓸 시간이 남았으면 열고 알려요`() =
        assertEquals(Decision.Allow(Outcome.FREE_OPEN, toast = true), decide("x", now, Fake(time = true)))

    @Test fun `아무것도 아니면 멈칫`() =
        assertEquals(Decision.Intervene(Method.TYPING), decide("x", now, Fake()))
}
