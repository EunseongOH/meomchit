package app.mumchit

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.mumchit.core.data.DiagLog
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Outcomes
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.R
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 한 번 연 앱은 멈칫 화면이 잠시 가려지거나 화면이 꺼져도 한 번으로만 세요. */
@RunWith(AndroidJUnit4::class)
class RepeatE2ETest {
    private val flags = android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = instrumentation.targetContext
    private val device by lazy { UiDevice.getInstance(instrumentation) }
    private val giveUp = By.text(ctx.getString(R.string.give_up))

    private fun shell(cmd: String): String {
        val pfd = instrumentation.getUiAutomation(flags).executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { String(it.readBytes()) }
    }

    private fun top() = shell("dumpsys activity activities").lines()
        .filter { "ResumedActivity" in it || "KeyguardShowing" in it || "isSleeping" in it || "ActivityRecord{" in it }.take(20).joinToString("\n")

    private fun attempts() = runBlocking {
        val today = EngineRuntime.get(ctx).todayKey()
        MumchitDatabase.get(ctx).attempts().forApp(NOISY, today, today)
    }

    @Before fun setUp() {
        androidx.test.uiautomator.Configurator.getInstance().uiAutomationFlags = flags
        shell("settings put secure enabled_accessibility_services app.mumchit/app.mumchit.engine.MumchitAccessibilityService")
        shell("settings put secure accessibility_enabled 1")
        runBlocking {
            MumchitDatabase.get(ctx).restrictedApps().upsert(RestrictedAppEntity(pkg = NOISY, label = "Noisy", rule = RestrictedAppEntity.RULE_EVERY))
        }
        device.pressHome()
        Thread.sleep(7_000) // 앞 테스트의 시도와 이어지지 않게요
    }

    @After fun tearDown() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        device.pressHome()
        shell("am force-stop $NOISY")
        runBlocking { MumchitDatabase.get(ctx).restrictedApps().upsert(RestrictedAppEntity(pkg = NOISY, label = "Noisy", rule = RestrictedAppEntity.RULE_EVERY, enabled = false)) }
    }

    private fun openNoisy(): Int {
        val before = attempts().size
        shell("am start -n $NOISY/$NOISY.NoisyActivity")
        assertNotNull("멈칫 화면이 떠요\n${DiagLog.report(ctx)}", device.wait(Until.findObject(giveUp), 15_000))
        Thread.sleep(1_500)
        return before
    }

    @Test fun peekingWindowDoesNotStartALoop() {
        val before = openNoisy()
        shell("am start -n $NOISY/$NOISY.PeekActivity")
        Thread.sleep(10_000)
        assertEquals("한 번 열었어요\n${DiagLog.report(ctx)}", 1, attempts().size - before)
        assertNotNull("멈칫 화면이 그대로 있어요", device.findObject(giveUp))
        // 고른 결과는 그 시도에 한 번만 남아요.
        shell("am broadcast -a $NOISY.QUIET")
        device.findObject(giveUp).click()
        Thread.sleep(7_000)
        assertEquals("그만둔 뒤에 새로 세지 않아요\n${DiagLog.report(ctx)}\n[맨 위 화면]\n${top()}", listOf("GAVE_UP"), attempts().sortedBy { it.startedAt }.drop(before).map { it.outcome })
        val today = runBlocking { EngineRuntime.get(ctx).today(NOISY) }
        assertEquals("화면에 쓰는 숫자와 기록이 같아요", attempts().count { it.outcome in Outcomes.COUNTED }, today.attempts)
    }

    @Test fun leavingForAMinuteCountsAsGivingUp() {
        val before = openNoisy()
        val gaveUp = runBlocking { EngineRuntime.get(ctx).today(NOISY) }.gaveUp
        // 진짜 앱처럼 홈으로 나간 뒤에는 신호를 보내지 않게 해요. 계속 보내면 다시 연 것으로 봐서 멈칫 화면이 또 떠요.
        shell("am broadcast -a $NOISY.QUIET")
        Thread.sleep(1_000)
        device.pressHome()
        Thread.sleep(8_000) // 5초가 지나면 새 시도예요
        openNoisy()
        device.pressHome()
        Thread.sleep(50_000)
        fun outcomes() = attempts().sortedBy { it.startedAt }.drop(before).map { it.outcome }
        assertEquals("아직 1분이 지나지 않았어요\n${DiagLog.report(ctx)}", listOf("LEFT", "LEFT"), outcomes())
        Thread.sleep(15_000)
        assertEquals("곧 다시 연 것은 빼고, 1분 동안 열지 않은 것만 참음이에요\n${DiagLog.report(ctx)}", listOf("LEFT", "STAYED_AWAY"), outcomes())
        assertEquals("멈칫 화면의 숫자도 같아요", gaveUp + 1, runBlocking { EngineRuntime.get(ctx).today(NOISY) }.gaveUp)
    }

    private fun interventions() = DiagLog.read(ctx).lines().count { NOISY in it && "Intervene" in it }

    @Test fun sleepingScreenIsNotCounted() {
        val before = openNoisy()
        val shownBefore = interventions()
        shell("input keyevent KEYCODE_SLEEP")
        Thread.sleep(10_000)
        assertEquals("화면이 꺼진 동안은 판정하지 않아요\n${DiagLog.report(ctx)}", shownBefore, interventions())
        assertEquals("화면이 꺼진 동안은 세지 않아요", 1, attempts().size - before)
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        assertShown("다시 켜면 멈칫 화면이 떠요")
    }

    @Test fun lockedScreenIsNotCounted() {
        shell("locksettings set-pin 1234")
        try {
            val before = openNoisy()
            val shownBefore = interventions()
            shell("input keyevent KEYCODE_SLEEP")
            Thread.sleep(3_000)
            shell("input keyevent KEYCODE_WAKEUP")
            Thread.sleep(8_000)
            assertEquals("잠긴 동안은 판정하지 않아요\n${DiagLog.report(ctx)}", shownBefore, interventions())
            assertEquals("잠긴 동안은 세지 않아요", 1, attempts().size - before)
            shell("wm dismiss-keyguard")
            Thread.sleep(2_000)
            shell("input text 1234")
            shell("input keyevent KEYCODE_ENTER")
            assertShown("잠금을 풀면 멈칫 화면이 떠요")
        } finally {
            shell("locksettings clear --old 1234")
        }
    }

    private fun assertShown(message: String) {
        val shown = device.wait(Until.findObject(giveUp), 10_000)
        assertNotNull("$message\n${DiagLog.report(ctx)}\n[맨 위 화면]\n${top()}", shown)
    }

    private companion object { const val NOISY = "app.mumchit.test" }
}
