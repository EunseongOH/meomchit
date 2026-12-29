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
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.Member
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.SentencePackId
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * 스토어 이미지에 쓸 실제 화면을 앱 언어별로 찍어요. 기록과 상대는 예시 값이고, 화면은 앱 코드를 그대로 띄워요.
 * store-shots 작업이 이 파일을 androidTest로 옮겨서 돌려요. 평소 E2E에는 들어가지 않아요.
 */
@RunWith(AndroidJUnit4::class)
class StoreShotsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    private class Sample(val app: String, val line: String, val half: String, val me: String, val friend: String, val bet: String)

    private val sample = when (InstrumentationRegistry.getArguments().getString("language")) {
        "ko" -> Sample("영상 앱", "지금 이걸 열면 30분이 사라져", "지금 이걸 열면", "나", "민지", "커피 사기")
        "ja" -> Sample("動画アプリ", "今これを開いたら30分が消える", "今これを開いたら", "わたし", "さくら", "コーヒーをおごる")
        else -> Sample("Videos", "Open this and 30 minutes are gone", "Open this and", "Me", "Emma", "Buy coffee")
    }

    private fun shot(name: String) {
        device.waitForIdle(); Thread.sleep(1_500)
        device.executeShellCommand("screencap -p /data/local/tmp/store_$name.png")
    }

    @Test fun intervention() {
        val pkg = "example.video"
        val day = EngineRuntime.get(ctx).todayKey()
        runBlocking {
            val db = MumchitDatabase.get(ctx)
            db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = sample.app, rule = RestrictedAppEntity.RULE_EVERY,
                escalate = false, packsOff = SentencePackId.entries.joinToString(",") { it.key }))
            db.sentences().upsert(SentenceEntity("store", sample.line))
            listOf("GAVE_UP", "PASSED", "GAVE_UP", "GAVE_UP", "PENDING").forEachIndexed { i, o ->
                db.attempts().insert(AttemptEntity("store$i", pkg, System.currentTimeMillis() - (5 - i) * 60_000L, day, o))
            }
        }
        Thread.sleep(2_000)
        ctx.startActivity(InterventionActivity.intent(ctx, pkg, null, Method.TYPING, timeUp = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue(device.wait(Until.hasObject(By.text(ctx.getString(R.string.give_up))), 20_000))
        shot("entry")
        device.findObject(By.text(ctx.getString(R.string.open_anyway))).click()
        assertTrue(device.wait(Until.hasObject(By.text(ctx.getString(R.string.open_reason_next))), 10_000))
        device.findObject(By.text(ctx.getString(R.string.open_reason_next))).click()
        assertTrue(device.wait(Until.hasObject(By.text(ctx.getString(R.string.typing_done))), 10_000))
        shot("typing")
        // 한 글자씩 따라 쓰는 중인 모습
        val target = sample.half
        for (i in 1..target.length) { device.findObject(By.clazz("android.widget.EditText")).text = target.take(i); Thread.sleep(150) }
        shot("typing_half")
    }

    @Test fun challenge() {
        val first = LocalDate.parse(EngineRuntime.get(ctx).todayKey()).plus(DatePeriod(days = -3))
        fun days(vararg n: Int) = n.withIndex().associate { (i, v) -> first.plus(DatePeriod(days = i)).toString() to v }
        fun member(id: String, name: String, d: Map<String, Int>) = Member(id, name, "example.video", sample.app, null, "accepted", false, null, first, d)
        val now = Clock.System.now()
        val c = Challenge("store", "duel", "me", 7, "fewer_opens", sample.bet, "active", false, now - 72.hours, now + 90.hours, now - 96.hours,
            listOf(member("me", sample.me, days(2, 1, 2, 0)), member("friend", sample.friend, days(1, 0, 1, 0))))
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
            assertTrue(device.wait(Until.hasObject(By.textContains(sample.friend)), 10_000))
            shot("challenge")
        }
    }
}
