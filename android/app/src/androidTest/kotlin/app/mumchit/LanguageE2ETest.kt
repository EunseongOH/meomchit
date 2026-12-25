package app.mumchit

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import app.mumchit.core.design.R as Design
import app.mumchit.feature.onboarding.R as Onb

/** 처음 켠 화면에서 언어를 바꾸면 화면도, 알림이 쓰는 앱 문구도 바로 그 언어가 돼요. 새로 설치한 앱에서 시작해요. */
@RunWith(AndroidJUnit4::class)
class LanguageE2ETest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context get() = instrumentation.targetContext.applicationContext
    private val device = UiDevice.getInstance(instrumentation)

    /** 지금 앱 언어와 상관없이 [language]로 된 문구 */
    private fun text(language: String, id: Int): String =
        app.createConfigurationContext(Configuration().apply { fontScale = 0f; setLocale(Locale.forLanguageTag(language)) }).getString(id)

    private fun tap(sel: BySelector) {
        val o = device.wait(Until.findObject(sel), 20_000) ?: throw AssertionError("못 찾았어요: $sel")
        o.click()
        device.waitForIdle()
        Thread.sleep(800)
    }

    private fun shot(name: String) {
        val pfds = listOf("mkdir -p /data/local/tmp/screens", "screencap -p /data/local/tmp/screens/language_$name.png")
        for (cmd in pfds) android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(cmd)).use { it.readBytes() }
    }

    /** [from] 언어로 보이는 첫 화면에서 [option]을 골라요. [to] 언어로 바뀌어야 해요. */
    private fun change(from: String, option: String, to: String) {
        tap(By.desc(text(from, Design.string.language_row)))
        device.wait(Until.hasObject(By.text(option)), 10_000)
        shot("${from}_sheet")
        tap(By.text(option))
        tap(By.text(text(from, Design.string.language_save)))
        if (!device.wait(Until.hasObject(By.text(text(to, Onb.string.start))), 20_000)) throw AssertionError("화면이 $to(으)로 바뀌지 않았어요")
        shot("${to}_splash")
        assertEquals(to, AppLanguage.of(app))
        assertEquals(text(to, Onb.string.start), app.getString(Onb.string.start))
        assertEquals(to, Locale.getDefault().language)
    }

    @Test
    fun changeLanguageOnFirstScreen() {
        // 앞의 테스트가 언어를 정해 뒀을 수 있어요. 휴대폰 언어(영어)에서 시작해요.
        AppLocale.choose(app, null)
        Thread.sleep(1_000)
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        change("en", "日本語", "ja")
        assertEquals("ja", AppLocale.chosen(app))
        change("ja", "한국어", "ko")
        change("ko", text("ko", Design.string.language_follow), "en")
        assertEquals(null, AppLocale.chosen(app))
    }
}
