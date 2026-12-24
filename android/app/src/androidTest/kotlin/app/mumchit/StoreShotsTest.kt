package app.mumchit

import android.content.Context
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.Member
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitTheme
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.InterventionActivity
import app.mumchit.engine.Method
import app.mumchit.engine.R
import app.mumchit.feature.account.ChallengeDetailScreen
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/** 스토어 이미지에 쓸 실제 화면을 찍어요. 기록과 상대는 예시 값이고, 화면은 앱 코드를 그대로 띄워요. */
@RunWith(AndroidJUnit4::class)
class StoreShotsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    private fun shot(name: String) {
        device.waitForIdle(); Thread.sleep(1_500)
        device.executeShellCommand("screencap -p /data/local/tmp/store_$name.png")
    }

    /** 에뮬레이터가 막 켜졌을 때 뜨는 시스템 창을 닫으면서 글자가 보일 때까지 기다려요. 안 보이면 그때 화면을 남겨요. */
    private fun waitFor(name: String, sel: BySelector) {
        repeat(20) {
            if (device.wait(Until.hasObject(sel), 1_500)) return
            device.findObject(By.res("android:id/aerr_wait"))?.click()
        }
        shot("fail_$name")
        val out = java.io.ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        throw AssertionError("$name: " + Regex("(text|package)=\"([^\"]+)\"").findAll(out).map { it.groupValues[2] }.distinct().joinToString(" / ").take(1500))
    }

    @Test fun intervention() {
        val pkg = "example.video"
        val day = EngineRuntime.get(ctx).todayKey()
        runBlocking {
            val db = MumchitDatabase.get(ctx)
            db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = "영상 앱", rule = RestrictedAppEntity.RULE_EVERY,
                escalate = false, packsOff = "basic,korean,world,english"))
            db.sentences().upsert(SentenceEntity("store", "지금 이걸 열면 30분이 사라져"))
            listOf("GAVE_UP", "PASSED", "GAVE_UP", "GAVE_UP", "PENDING").forEachIndexed { i, o ->
                db.attempts().insert(AttemptEntity("store$i", pkg, System.currentTimeMillis() - (5 - i) * 60_000L, day, o))
            }
        }
        Thread.sleep(2_000)
        ctx.startActivity(InterventionActivity.intent(ctx, pkg, null, Method.TYPING, timeUp = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor("entry", By.text(ctx.getString(R.string.give_up)))
        shot("entry")
        device.findObject(By.text(ctx.getString(R.string.open_anyway))).click()
        waitFor("typing", By.text(ctx.getString(R.string.typing_done)))
        shot("typing")
        // 한 글자씩 따라 쓰는 중인 모습
        val target = "지금 이걸 열면"
        for (i in 1..target.length) { device.findObject(By.clazz("android.widget.EditText")).text = target.take(i); Thread.sleep(150) }
        shot("typing_half")
    }

    @Test fun challenge() {
        val first = LocalDate.parse(EngineRuntime.get(ctx).todayKey()).plus(DatePeriod(days = -3))
        fun days(vararg n: Int) = n.withIndex().associate { (i, v) -> first.plus(DatePeriod(days = i)).toString() to v }
        fun member(id: String, name: String, d: Map<String, Int>) = Member(id, name, "example.video", "영상 앱", null, "accepted", false, null, first, d)
        val now = Clock.System.now()
        val c = Challenge("store", "duel", "me", 7, "fewer_opens", "커피 사기", "active", false, now - 72.hours, now + 90.hours, now - 96.hours,
            listOf(member("me", "나", days(2, 1, 2, 0)), member("minji", "민지", days(1, 0, 1, 0))))
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { a ->
                a.setContent {
                    MumchitTheme {
                        Box(Modifier.fillMaxSize().background(MumchitColors.White).systemBarsPadding()) {
                            ChallengeDetailScreen(c, "me", onBack = {}, onCheer = {}, onAgain = {}, onChanged = {})
                        }
                    }
                }
            }
            waitFor("challenge", By.textContains("민지"))
            shot("challenge")
        }
    }
}
