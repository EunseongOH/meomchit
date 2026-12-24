package app.mumchit

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.mumchit.core.data.DiagLog
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 제한한 앱을 처음부터 여러 번 열어도 매번 멈칫 화면이 떠요. 앱이 켜지면서 자기 화면을 연달아 띄워도 마찬가지예요. */
@RunWith(AndroidJUnit4::class)
class ReopenE2ETest {
    private val flags = android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = instrumentation.targetContext

    private fun shell(cmd: String): String {
        val pfd = instrumentation.getUiAutomation(flags).executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { String(it.readBytes()) }
    }

    @Before fun setUp() {
        androidx.test.uiautomator.Configurator.getInstance().uiAutomationFlags = flags
        shell("settings put secure enabled_accessibility_services app.mumchit/app.mumchit.engine.MumchitAccessibilityService")
        shell("settings put secure accessibility_enabled 1")
        Thread.sleep(3_000)
    }

    @Test fun everyColdStartIsStopped() {
        val device = UiDevice.getInstance(instrumentation)
        val pkg = listOf("com.google.android.contacts", "com.android.contacts").first { ctx.packageManager.getLaunchIntentForPackage(it) != null }
        runBlocking {
            MumchitDatabase.get(ctx).restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = "연락처", rule = RestrictedAppEntity.RULE_EVERY))
        }
        Thread.sleep(2_000)
        // 다른 테스트가 이 앱을 방금 열었으면 봐주기 시간이라 그냥 열려요. 나간 기록을 지우고 시작해요.
        device.pressHome()
        Thread.sleep(1_500)
        EngineRuntime.get(ctx).clearLeft(pkg)
        val giveUp = By.text(ctx.getString(R.string.give_up))
        val missed = mutableListOf<Int>()
        repeat(ROUNDS) { round ->
            device.pressHome()
            // 처음 깔았을 때처럼 비우고, 한 번 열어 그만둔 다음 다시 열어요.
            shell("pm clear $pkg")
            Thread.sleep(2_000)
            ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val first = device.wait(Until.findObject(giveUp), 15_000)
            first?.click()
            Thread.sleep(3_500)
            device.pressHome()
            Thread.sleep(1_500)
            ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val shown = device.wait(Until.hasObject(giveUp), 10_000)
            // 잠시 떴다가 가려지는 것도 잡아요.
            Thread.sleep(2_500)
            val stays = device.hasObject(giveUp)
            android.util.Log.i("ReopenE2E", "round $round first=${first != null} shown=$shown stays=$stays")
            if (first == null || !shown || !stays) missed += round
        }
        device.pressHome()
        assertTrue("멈칫 화면이 안 뜬 회차: $missed / $ROUNDS\n[판정 기록]\n${DiagLog.report(ctx)}", missed.isEmpty())
    }

    private companion object { const val ROUNDS = 4 }
}
