package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatGuardTest {
    private val guard = RepeatGuard()
    private val attempt = RepeatGuard.Attempt("1", APP, Method.TYPING)

    @Test fun `곧바로 다시 뜨면 몇 번이든 같은 시도예요`() {
        guard.onRecorded(attempt, 0)
        // 실제 기록처럼 0.8초마다 60번
        repeat(60) { i ->
            guard.onFinished("1", Outcome.LEFT, i * 800L + 700)
            assertEquals(attempt, guard.resume(APP, i * 800L + 800))
        }
    }

    @Test fun `시간이 지나서 다시 열면 새 시도예요`() {
        guard.onRecorded(attempt, 0)
        guard.onFinished("1", Outcome.LEFT, 60_000)
        assertEquals(attempt, guard.resume(APP, 60_000 + RepeatGuard.WINDOW_MS))
        assertNull(guard.resume(APP, 60_001 + 2 * RepeatGuard.WINDOW_MS))
    }

    @Test fun `오래 떠 있던 화면이 잠시 가려졌다 다시 떠도 같은 시도예요`() {
        guard.onRecorded(attempt, 0)
        guard.onHidden(APP, 60_000)
        assertEquals(attempt, guard.resume(APP, 60_100))
    }

    @Test fun `고른 뒤에 다시 열면 바로 열어도 새 시도예요`() {
        listOf(Outcome.GAVE_UP, Outcome.PASSED, Outcome.EMERGENCY).forEach {
            guard.onRecorded(attempt, 0)
            guard.onFinished("1", it, 100)
            assertNull(guard.resume(APP, 200))
        }
    }

    @Test fun `다른 앱은 새 시도예요`() {
        guard.onRecorded(attempt, 0)
        assertNull(guard.resume("com.example.other", 100))
    }

    private companion object { const val APP = "com.example.app" }
}
