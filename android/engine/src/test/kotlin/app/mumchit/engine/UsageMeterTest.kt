package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageMeterTest {
    private val m = UsageMeter()

    @Test fun `앞에 있던 시간만 앱마다 나눠 재요`() {
        assertEquals(null, m.switchTo("a", 1_000))
        assertEquals(UsageMeter.Slice("a", 2_000), m.take(3_000))
        assertEquals(UsageMeter.Slice("a", 500), m.switchTo(null, 3_500))
        assertEquals(null, m.take(9_000))
        assertEquals(null, m.switchTo("b", 10_000))
        assertEquals(UsageMeter.Slice("b", 1_000), m.switchTo("a", 11_000))
    }

    @Test fun `5분 남았을 때와 다 됐을 때를 놓치지 않게 다시 봐요`() {
        assertEquals(30_000L, UsageMeter.nextCheckMs(null))
        assertEquals(30_000L, UsageMeter.nextCheckMs(600_000))
        assertEquals(10_000L, UsageMeter.nextCheckMs(310_000))
        assertEquals(30_000L, UsageMeter.nextCheckMs(300_000))
        assertEquals(4_000L, UsageMeter.nextCheckMs(4_000))
        assertEquals(200L, UsageMeter.nextCheckMs(1))
    }
}
