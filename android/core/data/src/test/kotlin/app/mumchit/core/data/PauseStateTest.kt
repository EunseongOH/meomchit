package app.mumchit.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseStateTest {
    private val hour = 3_600_000L
    private val minute = 60_000L
    private val start = 1_000 * hour
    private val pause = PauseState(untilWall = start + hour, startedElapsed = 50 * hour, durationMs = hour)

    @Test fun `1시간 쉬다가 20분 뒤 재부팅하면 남은 40분을 이어서 쉬어요`() {
        val wall = start + 20 * minute
        val p = pause.afterReboot(wall, elapsedMs = minute)!!
        assertEquals("끝나는 시각은 그대로예요", pause.untilWall, p.untilWall)
        assertEquals(40 * minute, p.leftMs(wall, minute))
        assertTrue(p.isActive(wall + 40 * minute - 1, 41 * minute - 1))
        assertTrue(!p.isActive(wall + 40 * minute, 41 * minute))
    }

    @Test fun `꺼 둔 사이에 끝났으면 이어 가지 않아요`() = assertNull(pause.afterReboot(start + hour, elapsedMs = minute))

    @Test fun `시계를 뒤로 돌려도 고른 시간보다 오래 쉬지 않아요`() {
        val p = pause.afterReboot(start - 24 * hour, elapsedMs = minute)!!
        assertEquals(hour, p.leftMs(start - 24 * hour, minute))
    }
}
