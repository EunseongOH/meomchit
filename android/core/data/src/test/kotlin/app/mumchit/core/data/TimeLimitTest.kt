package app.mumchit.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeLimitTest {
    @Test fun `쓴 시간과 남은 시간을 더하면 늘 정한 시간이에요`() {
        listOf(0L, 1L, 59_999L, 60_000L, 1_100_500L, 1_800_000L).forEach { used ->
            assertEquals(30, TimeLimit.usedMin(used) + TimeLimit.leftMin(TimeLimit.leftMs(30, used)))
        }
    }

    @Test fun `넘겨 쓰면 남은 시간은 0이에요`() {
        assertEquals(0L, TimeLimit.leftMs(30, 2_000_000))
    }
}
