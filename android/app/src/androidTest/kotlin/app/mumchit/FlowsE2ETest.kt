package app.mumchit

import android.content.Context
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.PauseState
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.Track
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.InterventionActivity
import app.mumchit.engine.Method
import app.mumchit.engine.Outcome
import app.mumchit.engine.SentenceBook
import app.mumchit.core.design.MumchitTheme
import app.mumchit.engine.nameRes
import app.mumchit.feature.account.ChallengeCreateScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import app.mumchit.feature.onboarding.R as Onb
import app.mumchit.core.design.R as Design
import app.mumchit.engine.R as Eng
import app.mumchit.feature.sentences.R as Sen
import app.mumchit.feature.settings.R as Set

/**
 * 기기 E2E. 새로 설치한 앱으로 실제 이용자처럼 끝까지 가요.
 * 권한 켜기(셸) → 온보딩 → 홈 → 다른 앱 열기 → 멈칫 화면 → 그만두기 → 기록 확인 → 탭과 설정 화면 모두 열어 보기.
 * 로그인과 친구 흐름은 서버 E2E(supabase/e2e)에서 확인해요.
 */
@RunWith(AndroidJUnit4::class)
class FlowsE2ETest {

    companion object {
        private const val PKG = "app.mumchit"
        /** 제한해 볼 앱. 에뮬레이터 이미지마다 깔린 앱이 달라서 있는 것 중 하나를 골라요(설정 앱은 멈칫이 일부러 빼요). */
        private val CANDIDATES = listOf(
            "com.android.contacts", "com.google.android.contacts", "com.android.deskclock", "com.google.android.deskclock",
            "com.android.calendar", "com.google.android.calendar", "com.android.chrome", "com.android.camera2",
        )

        // 테스트 도구(UiAutomation)는 기본으로 다른 접근성 서비스를 꺼 둬요. 멈칫 서비스가 살아 있게 이 플래그로 붙어요.
        private const val FLAGS = android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES

        private fun shell(cmd: String): String {
            val pfd = InstrumentationRegistry.getInstrumentation().getUiAutomation(FLAGS).executeShellCommand(cmd)
            return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { String(it.readBytes()) }
        }

        /** 사람이 설정에서 켜는 권한을 셸로 켜요. 접근성은 앱이 뜨기 전에 켜 둬야 온보딩이 자동으로 넘어가요. */
        @BeforeClass
        @JvmStatic
        fun grant() {
            androidx.test.uiautomator.Configurator.getInstance().uiAutomationFlags = FLAGS
            shell("pm grant $PKG android.permission.POST_NOTIFICATIONS")
            shell("appops set $PKG GET_USAGE_STATS allow")
            shell("dumpsys deviceidle whitelist +$PKG")
            shell("settings put secure enabled_accessibility_services $PKG/app.mumchit.engine.MumchitAccessibilityService")
            shell("settings put secure accessibility_enabled 1")
            // 그냥 열림 알림은 2초만 떠요. 느린 에뮬레이터에서도 볼 수 있게 접근성의 안내 시간을 늘려 둬요.
            shell("settings put secure accessibility_non_interactive_ui_timeout_ms 15000")
            Thread.sleep(3_000)
        }
    }

    /** 문장 파일이 앱에 들어 있고 빨리 읽히는지. 걸린 시간은 결과에 남겨요. */
    @Test
    fun sentenceFileLoadsFast() {
        val start = System.nanoTime()
        val book = ctx.resources.openRawResource(Eng.raw.classics).bufferedReader().useLines { app.mumchit.engine.SentenceBook.parse(it) }
        val ms = (System.nanoTime() - start) / 1_000_000.0
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply { putString("sentence_load_ms", "$ms") })
        assertTrue((SentencePackId.available(AppLanguage.of(ctx)) - SentencePackId.BASIC).all { book[it].isNotEmpty() })
        assertTrue("문장 파일을 읽는 데 ${ms}ms 걸렸어요", ms < 1_000)
    }

    /** 재부팅하면 경과 시간이 되돌아가요. 저장해 둔 쉬기가 남은 시간만큼 이어지는지 봐요. */
    @Test
    fun snoozeContinuesAfterReboot() = runBlocking {
        val store = SettingsStore(ctx)
        try {
            val elapsed = android.os.SystemClock.elapsedRealtime()
            store.setPause(PauseState(System.currentTimeMillis() + 600_000, elapsed + 3_600_000, 900_000))
            val left = store.continuePauseAfterReboot()?.leftMs(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()) ?: 0
            assertTrue("남은 10분을 이어서 쉬어야 해요: $left", left in 590_000L..600_000L)
            assertTrue("한 번 이어 간 뒤에는 그대로예요", store.continuePauseAfterReboot() == null)
            assertTrue(store.settings.first().pause!!.isActive(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime()))
        } finally {
            store.setPause(null)
        }
    }

    /** ChallengeCreate: 도전의 하루 시작 시간은 내 설정이 골라져 있고, 직접 정하기에서 30분씩 바꿔요. 로그인 없이 화면만 띄워요. */
    @Test
    fun challengeDayStartIsPickedWhenCreating() {
        fun text(min: Int) = if (min % 60 == 0) s(Design.string.am_hour, min / 60) else s(Design.string.am_hour_half, min / 60)
        val mine = runBlocking { SettingsStore(ctx).settings.first().dayStartMin }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { a -> a.setContent { MumchitTheme { ChallengeCreateScreen(null, {}) {} } } }
            scrollTo(s(Design.string.day_start_custom))
            waitText(text(mine))
            shot("challenge_create")
            tap(s(Design.string.day_start_custom))
            tapDescription(s(Design.string.step_later))
            waitText(text(mine + 30))
            shot("challenge_create_custom")
        }
    }

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device: UiDevice get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private fun s(id: Int, vararg args: Any) = ctx.getString(id, *args)

    // 화면은 접근성 트리로만 다뤄요(UiAutomator). 사람이 보는 것과 같고, 앱 안쪽 동기화에 기대지 않아요.
    private fun screen(): String = java.io.ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        .lines().mapNotNull { l -> Regex("(text|content-desc)=\"([^\"]+)\"").findAll(l).map { it.groupValues[2] }.joinToString(" / ").ifBlank { null } }
        .joinToString("\n").take(4000)

    /** 에뮬레이터가 막 켜졌을 때 뜨는 "응답 없음" 창을 닫아요. 멈칫과 상관없는 시스템 창이에요. */
    private fun dismissSystemDialogs(): Boolean {
        val anr = device.findObject(By.textContains("isn't responding")) ?: device.findObject(By.textContains("응답하지 않"))
            ?: device.findObject(By.textContains("keeps stopping"))
        if (anr == null) return false
        (device.findObject(By.text("Wait")) ?: device.findObject(By.text("대기")) ?: device.findObject(By.text("Close app")))?.click()
        device.waitForIdle(); Thread.sleep(800)
        return true
    }

    private fun find(sel: BySelector, what: String, timeoutMs: Long = 15_000): UiObject2 {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            device.wait(Until.findObject(sel), 2_000)?.let { return it }
            if (dismissSystemDialogs()) continue
        }
        throw AssertionError("못 찾았어요: $what\n--- 지금 화면 ---\n${screen()}")
    }

    private fun waitText(text: String, timeoutMs: Long = 15_000) { find(By.textContains(text), text, timeoutMs) }

    /** 화면이 바뀌는 중이면 찾은 것이 사라질 수 있어요. 그땐 다시 찾아서 눌러요. */
    private fun clickFresh(sel: BySelector, what: String, timeoutMs: Long) {
        repeat(4) { i ->
            try {
                find(sel, what, timeoutMs).click()
                device.waitForIdle(); Thread.sleep(800)
                return
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                if (i == 3) throw e
                Thread.sleep(500)
            }
        }
    }

    private fun tap(text: String, timeoutMs: Long = 15_000) = clickFresh(By.text(text), "'$text'", timeoutMs)

    private fun tapDescription(desc: String) = clickFresh(By.desc(desc), "설명이 '$desc'인 것", 10_000)

    /** 글자가 화면에 보일 때까지 위로 밀어요(아래에 있는 줄). 끝까지 밀어도 없으면 그냥 돌아가요. */
    private fun scrollTo(text: String, up: Boolean = false) {
        repeat(8) {
            if (device.findObject(By.text(text)) != null) return
            val h = device.displayHeight; val w = device.displayWidth
            if (up) device.swipe(w / 2, h / 3, w / 2, h * 3 / 4, 20) else device.swipe(w / 2, h * 3 / 4, w / 2, h / 3, 20)
            device.waitForIdle(); Thread.sleep(300)
        }
    }

    /** 지금 화면을 언어별로 남겨요. 글자가 잘리거나 어색하게 줄이 바뀌는지 사람이 볼 때 써요. */
    private fun shot(name: String) {
        Thread.sleep(400) // 화면이 바뀌는 움직임이 끝날 때까지
        shell("mkdir -p /data/local/tmp/screens")
        shell("screencap -p /data/local/tmp/screens/${AppLanguage.of(ctx)}_${"%02d".format(++shots)}_$name.png")
    }
    private var shots = 0

    /** 휴대폰에 모아 둔 이용 기록 */
    private fun events() = runBlocking { Track.batch(limit = 5_000)?.events.orEmpty() }

    private fun back() { device.pressBack(); device.waitForIdle(); Thread.sleep(600) }

    /**
     * 칸에 [text]까지 쓰고 화면에 반영될 때까지 기다려요. 한 글자가 반영되기 전에 다음 글자를 넣으면
     * 앱이 붙여넣기로 보고 그 뒤를 모두 받지 않아요.
     */
    private fun typeUpTo(field: BySelector, text: String) {
        repeat(3) {
            runCatching { find(field, "쓰는 칸").text = text } // 화면이 바뀌는 중이면 찾은 칸이 사라질 수 있어요
            val end = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < end) {
                if (runCatching { device.findObject(field)?.text }.getOrNull() == text) return
                Thread.sleep(50)
            }
        }
        throw AssertionError("'$text'까지 쓰지 못했어요\n--- 지금 화면 ---\n${screen()}")
    }

    /**
     * [title]이 있는 화면에서 뒤로 가요. 막 켜진 에뮬레이터에서는 홈 앱의 "응답 없음" 창이 뒤로 가기를 가로채기도 해요.
     * 그 창을 닫고, 화면이 그대로면 다시 눌러요.
     */
    private fun backFrom(title: String) {
        repeat(3) {
            dismissSystemDialogs()
            back()
            if (device.wait(Until.gone(By.textContains(title)), 3_000) == true) return
        }
    }

    /** 이유에서 "기타"를 고르고 직접 써요. */
    private fun writeReason(text: String) {
        val other = s(Eng.string.reason_write)
        scrollTo(other)
        tap(other)
        typeUpTo(By.clazz("android.widget.EditText"), text)
    }

    /** 창 목록에서 그냥 열림 알림 창 부분. 없으면 빈 글이에요. */
    private fun passToastWindow(): String = shell("dumpsys window windows").split(Regex("(?m)^  Window #"))
        .firstOrNull { "MumchitPassToast" in it.lineSequence().first() }.orEmpty()

    private fun openMumchit() {
        repeat(3) { dismissSystemDialogs() }
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        device.wait(Until.hasObject(By.pkg(PKG).depth(0)), 10_000)
    }

    @Test
    fun firstRunToInterventionAndAllScreens() {
        openMumchit()
        // 1. 온보딩
        shot("splash")
        tap(s(Onb.string.start))                       // Splash
        waitText(s(Onb.string.skip))
        shot("intro")
        tap(s(Onb.string.skip))                        // Intro
        waitText(s(Onb.string.goal_title).lines().first())
        shot("goal")
        tap(s(Onb.string.next))                        // Goal
        // Permission: 접근성이 켜져 있어서 권장 권한 화면으로 바로 넘어가요. 권장 권한도 모두 켜져 있어요.
        waitText(s(Onb.string.more_title_done), 20_000)
        shot("permission_more")
        tap(s(Onb.string.next))                        // PermissionMore
        // AppSelect: 기기 설정 앱을 제한 앱으로 골라요
        val pm = ctx.packageManager
        val TARGET = CANDIDATES.first { pm.getLaunchIntentForPackage(it) != null }
        val settingsLabel = pm.getApplicationLabel(pm.getApplicationInfo(TARGET, 0)).toString()
        find(By.scrollable(true), "앱 목록", 20_000)
        Thread.sleep(1_500) // 설치된 앱을 읽는 시간
        runCatching { UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView(settingsLabel) }
        tap(settingsLabel, 20_000)
        shot("app_select")
        tap(s(Onb.string.app_select_done, 1))
        shot("rule_first")
        tap(s(Onb.string.rule_time))                   // RuleFirst: 정한 시간이 지나면
        waitText(s(Onb.string.rule_time_n))
        shot("rule_first_time")
        tap(s(Onb.string.rule_every))                  // 열 때마다
        tap(s(Onb.string.next))
        shot("method_pick")
        tap(s(Onb.string.next))                        // MethodPick
        shot("preview")
        tap(s(Onb.string.preview_try))                 // Preview: 문장 쓰는 화면까지 체험해요
        tap(s(Eng.string.open_anyway))
        waitText(s(Eng.string.open_reason_title))
        shot("open_reason")
        tap(s(Eng.string.open_reason_next))
        waitText(s(Eng.string.typing_title))
        shot("typing")
        backFrom(s(Eng.string.typing_title))
        waitText(s(Onb.string.done_title))
        shot("onboarding_done")
        tap(s(Onb.string.start))                       // Done
        waitText(settingsLabel)                        // 홈에 제한 앱이 보여요
        shot("home_first")
        // 이용 기록: 온보딩은 남고, 멈칫 화면 기록은 동의하기 전에는 남지 않아요
        val first = events()
        assertTrue("온보딩 기록이 있어야 해요: $first", listOf("app_open", "onboarding_preview", "onboarding_done").all { n -> first.any { it.name == n } })
        assertTrue("본 화면이 남아야 해요: $first", listOf("Splash", "Goal", "AppSelect", "Done", "Main").all { n -> first.any { it.props == "{\"screen\":\"$n\"}" } })
        assertTrue("동의 전에는 멈칫 화면 기록이 없어야 해요: $first", first.none { it.name in Event.pauseKeys })
        Track.setPause(true, "settings")

        // 2. 제한한 앱을 열면 멈칫 화면이 떠요(접근성 서비스 → InterventionActivity)
        device.pressHome()
        Thread.sleep(1_000)
        ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val giveUp = s(Eng.string.give_up)
        if (runCatching { find(By.text(giveUp), giveUp, 20_000) }.isFailure) {
            val windows = java.io.ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString().take(3000)
            val a11y = shell("dumpsys accessibility").lines().filter { "mumchit" in it || "Bound" in it || "Enabled" in it }.take(20).joinToString("\n")
            val top = shell("dumpsys activity activities").lines().filter { "topResumedActivity" in it || "ResumedActivity" in it }.take(5).joinToString("\n")
            throw AssertionError("멈칫 화면이 뜨지 않았어요\n[판정 기록]\n${app.mumchit.core.data.DiagLog.report(ctx)}\n[접근성]\n$a11y\n[맨 위 화면]\n$top\n[창]\n$windows")
        }
        shot("entry")
        device.findObject(By.text(giveUp)).click()
        assertTrue("잘 참았어 화면", device.wait(Until.hasObject(By.text(s(Eng.string.success_title))), 10_000))
        shot("success")

        // 3. 기록에 참은 횟수가 남아요
        val today = EngineRuntime.get(ctx).todayKey()
        val gaveUp = runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }.count { it.outcome == "GAVE_UP" }
        assertTrue("참은 기록이 있어야 해요: $gaveUp", gaveUp >= 1)

        val sent = events()
        assertTrue("동의하면 멈칫 화면 결과가 남아야 해요: $sent", sent.any { it.name == "intervention_result" && "GAVE_UP" in it.props })
        assertTrue("앱 이름은 어디에도 없어야 해요: $sent", sent.none { TARGET in it.props || settingsLabel in it.props })
        // 끄면 휴대폰에 모아 둔 것도 지우고, 다시 켜도 멈칫 화면 기록은 새로 동의해야 해요
        Track.setBasic(false)
        assertTrue("끄면 모아 둔 기록이 없어야 해요", events().isEmpty())
        Track.setBasic(true)

        // 3-1. 급한 일로 연 뒤 앱을 계속 쓰면 멈칫 화면이 또 뜨거나 시도가 늘지 않아요
        Thread.sleep(3_000)
        device.pressHome()
        Thread.sleep(1_500)
        ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.text(giveUp), giveUp, 20_000)
        val emergency = s(Eng.string.emergency_link, 0).substringBefore("0").trim()
        clickFresh(By.textContains(emergency), emergency, 10_000)
        shot("emergency")
        writeReason("0123456789012345678")
        find(By.clazz("android.widget.EditText"), "이유 쓰는 칸").text = "0123456789012345678901234" // 20자를 넘으면 받지 않아요
        shot("emergency_note")
        device.pressEnter()                            // 완료: 키보드를 닫아요
        Thread.sleep(1_000)
        scrollTo(s(Eng.string.emergency_open))
        tap(s(Eng.string.emergency_open))
        Thread.sleep(2_000)
        val before = runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }
        assertTrue("급한 일 기록과 직접 쓴 이유가 있어야 해요: $before", before.any { it.outcome == "EMERGENCY" && it.reasonNote == "0123456789012345678" })
        // 알림창을 내렸다 올리면 같은 앱의 창 신호가 다시 와요
        repeat(3) {
            device.openNotification(); Thread.sleep(1_500)
            shell("cmd statusbar collapse"); Thread.sleep(1_500)
        }
        assertTrue("쓰는 중에 멈칫 화면이 또 떴어요\n${app.mumchit.core.data.DiagLog.report(ctx)}", device.findObject(By.text(giveUp)) == null)
        val after = runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }
        assertTrue("쓰는 중에 시도가 늘었어요: ${before.size} -> ${after.size}\n${app.mumchit.core.data.DiagLog.report(ctx)}", before.size == after.size)
        device.pressHome()

        // 3-2. 그냥 열기 규칙이면 멈칫 화면 없이 열리고, 위쪽에 쉼이 알림(PassToast)이 떠요
        Thread.sleep(3_000)
        for ((shot, left, message) in listOf(
            Triple("left", 1, s(Eng.string.pass_toast_left, 1)),
            Triple("last", 0, s(Eng.string.pass_toast_last)),
        )) {
            device.pressHome()
            Thread.sleep(1_000)
            // 이번에 열고 나면 딱 left번 남게 맞춰요. 앞에서 몇 번 열었는지에 기대지 않아요.
            runBlocking {
                val db = MumchitDatabase.get(ctx)
                val used = db.attempts().forApp(TARGET, today, today).count { it.outcome == "FREE_OPEN" }
                val rule = db.restrictedApps().observe(TARGET).first()!!
                db.restrictedApps().upsert(rule.copy(rule = RestrictedAppEntity.RULE_N_FREE, freeN = used + 1 + left))
            }
            Thread.sleep(2_000)
            // 방금 나온 앱은 봐주기 시간이라 다시 세지 않아요. 기다리는 대신 나간 기록을 지워요.
            EngineRuntime.get(ctx).clearLeft(TARGET)
            val open = Runnable { ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            // 누를 수 없는 창이라 UiAutomator의 화면 목록에는 없어요. 문구는 읽어 주기 신호로, 자리는 창 목록으로 확인해요.
            try {
                InstrumentationRegistry.getInstrumentation().getUiAutomation(FLAGS)
                    .executeAndWaitForEvent(open, { e -> e.packageName == PKG && e.text.any { it.toString() == message } }, 20_000)
            } catch (e: java.util.concurrent.TimeoutException) {
                throw AssertionError("그냥 열림 알림이 안 떴어요: $message\n[판정 기록]\n${app.mumchit.core.data.DiagLog.report(ctx)}\n[오류 기록]\n${app.mumchit.core.data.CrashLog.read(ctx)}", e)
            }
            Thread.sleep(500) // 나타나는 움직임이 끝날 때까지
            val window = passToastWindow()
            val bottom = Regex("""\bframe=\[\d+,\d+]\[\d+,(\d+)]""").find(window)?.groupValues?.get(1)?.toInt()
            assertTrue("알림은 화면 위쪽에 떠요:\n$window", bottom != null && bottom < device.displayHeight / 4)
            shell("screencap -p /data/local/tmp/pass_toast_$shot.png")
        }
        device.pressHome()
        val end = System.currentTimeMillis() + 5_000
        while (passToastWindow().isNotEmpty() && System.currentTimeMillis() < end) Thread.sleep(300)
        assertTrue("앱에서 나가면 알림도 사라져요", passToastWindow().isEmpty())

        // 3-2-1. 정한 시간 규칙이면 쓰던 중에도 시간이 다 되는 순간 멈칫하고, 그 뒤로는 열 때마다 멈칫해요
        val runtime = EngineRuntime.get(ctx)
        val limitMin = 10
        runBlocking {
            val db = MumchitDatabase.get(ctx)
            db.restrictedApps().upsert(db.restrictedApps().observe(TARGET).first()!!.copy(rule = RestrictedAppEntity.RULE_TIME, timeMin = limitMin))
            // 5분 10초가 남게 맞춰서, 열고 조금 뒤에 5분 남았다는 알림이 뜨는지 봐요.
            db.usage().deleteAll()
            db.usage().add(TARGET, today, 290_000)
            runtime.invalidateCounts()
        }
        Thread.sleep(2_000)
        runtime.clearLeft(TARGET)
        val soon = s(Eng.string.pass_toast_time_soon, s(Eng.string.duration_m, 5))
        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation(FLAGS).executeAndWaitForEvent(
                { ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                { e -> e.packageName == PKG && e.text.any { it.toString() == soon } }, 40_000)
        } catch (e: java.util.concurrent.TimeoutException) {
            throw AssertionError("5분 남았다는 알림이 안 떴어요: $soon\n[판정 기록]\n${app.mumchit.core.data.DiagLog.report(ctx)}\n[오류 기록]\n${app.mumchit.core.data.CrashLog.read(ctx)}", e)
        }
        Thread.sleep(500)
        shot("time_soon")
        runBlocking { runtime.addUsage(TARGET, 285_000) } // 쓰는 중에 시간이 거의 다 된 것으로
        val limitUp = s(Eng.string.limit_up_bubble, s(Eng.string.duration_m, limitMin))
        find(By.text(limitUp), "$limitUp\n${app.mumchit.core.data.DiagLog.report(ctx)}", 60_000)
        shot("time_limit_up")
        val attemptsBefore = runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }.size
        tap(s(Eng.string.time_up_stop))
        waitText(s(Eng.string.success_title))
        Thread.sleep(4_000)
        assertTrue("쓰던 중에 뜬 화면은 새 시도로 세지 않아요",
            attemptsBefore == runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }.size)
        ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitText(s(Eng.string.limit_spent_bubble, s(Eng.string.duration_m, limitMin)), 20_000)
        shot("time_limit_entry")
        tap(giveUp)
        waitText(s(Eng.string.success_title))
        Thread.sleep(4_000)

        // 3-3. 많이 열어서 여러 문장을 이어 쓸 때, 한 문장을 다 쓰면 체크가 보이고 다음 문장으로 넘어가요
        runBlocking {
            val db = MumchitDatabase.get(ctx)
            db.restrictedApps().upsert(db.restrictedApps().observe(TARGET).first()!!.copy(escalate = true))
            repeat(7) { EngineRuntime.get(ctx).record(TARGET, Outcome.GAVE_UP) }
        }
        Thread.sleep(2_000)
        // 고른 문장이 길면 한 문장만 나올 때도 있어요. 여러 문장이 나올 때까지 다시 열어요.
        val book = SentenceBook.get(ctx)
        fun shownSentences() = device.findObjects(By.pkg(PKG)).mapNotNull { o -> runCatching { o.text }.getOrNull() }.filter { book.find(it) != null }
        for (attempt in 1..6) {
            ctx.startActivity(InterventionActivity.intent(ctx, TARGET, attemptId = null, method = Method.TYPING, timeUp = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            tap(s(Eng.string.open_anyway), 20_000)
            tap(s(Eng.string.open_reason_next))
            waitText(s(Eng.string.typing_title))
            if (shownSentences().size > 1) break
            device.pressHome()
            Thread.sleep(2_000)
        }
        val shown = shownSentences()
        assertTrue("여러 문장이 나와야 해요: $shown", shown.size > 1)
        shot("typing_many")
        assertTrue("아직 다 쓴 문장이 없어요", device.findObject(By.desc(s(Eng.string.sentence_done))) == null)
        // 붙여넣기는 막혀 있어서 한 글자씩 늘려요. 앞 글자가 화면에 들어간 뒤에 다음 글자를 넣어야 붙여넣기로 보지 않아요.
        val input = By.clazz("android.widget.EditText")
        for (n in 1..shown.first().length) {
            val part = shown.first().take(n)
            find(input, "따라 쓰는 칸").text = part
            assertTrue("글자가 들어가야 해요: $part", device.wait(Until.hasObject(By.clazz("android.widget.EditText").text(part)), 5_000))
        }
        find(By.desc(s(Eng.string.sentence_done)), "다 쓴 문장 체크")
        assertTrue("첫 문장만 다 썼어요", device.findObjects(By.desc(s(Eng.string.sentence_done))).size == 1)
        shot("typing_many_next")
        device.pressHome()

        // 3-4. 쉬는 시간이 끝나면 앱을 그대로 쓰고 있어도 바로 멈칫해요. 이어서 이유와 시간을 고르고 열면 기록에 남아요
        Thread.sleep(3_000)
        val db = MumchitDatabase.get(ctx)
        val rule = runBlocking { db.restrictedApps().observe(TARGET).first()!! }
        runBlocking {
            db.restrictedApps().upsert(rule.copy(rule = RestrictedAppEntity.RULE_EVERY, method = RestrictedAppEntity.METHOD_MEDITATION,
                meditationSec = 1, escalate = false, passMinutes = null))
        }
        Thread.sleep(2_000)
        EngineRuntime.get(ctx).clearLeft(TARGET)
        fun usedMs() = runBlocking { db.usage().forDay(today) }.firstOrNull { it.pkg == TARGET }?.ms ?: 0
        val usedBefore = usedMs()
        val snoozeMs = 20_000L
        val snoozeFrom = android.os.SystemClock.elapsedRealtime()
        runBlocking { SettingsStore(ctx).setPause(PauseState(System.currentTimeMillis() + snoozeMs, snoozeFrom, snoozeMs)) }
        Thread.sleep(1_000)
        ctx.startActivity(pm.getLaunchIntentForPackage(TARGET)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.text(giveUp), giveUp, 40_000)
        val snoozed = android.os.SystemClock.elapsedRealtime() - snoozeFrom
        assertTrue("쉬는 시간보다 먼저 멈칫하면 안 돼요: ${snoozed}ms", snoozed >= snoozeMs)
        Thread.sleep(1_000)
        val counted = usedMs() - usedBefore
        assertTrue("쉬는 동안 쓴 시간은 세지 않아요: ${counted}ms", counted < 3_000)
        assertTrue("쉬는 중에 연 기록이 있어야 해요", runBlocking { db.attempts().forApp(TARGET, today, today) }.any { it.outcome == "PAUSED_OPEN" })
        tap(s(Eng.string.open_anyway))
        tap(s(Eng.string.emergency_reason_work))
        tap(s(Eng.string.open_reason_next))
        tap(s(Eng.string.meditation_done))
        tap(s(Eng.string.minutes, 15))
        Thread.sleep(2_000)
        val passed = runBlocking { db.attempts().forApp(TARGET, today, today) }.filter { it.outcome == "PASSED" }
        assertTrue("쓰기로 한 시간과 이유가 남아야 해요: $passed", passed.any { it.passMinutes == 15 && it.emergencyReason == "work" })
        device.pressHome()
        Thread.sleep(1_500)
        // 같은 앱을 쓰는 다음 테스트가 통과 시간이나 봐주기 시간에 걸리지 않게 끝내 둬요.
        EngineRuntime.get(ctx).grantPass(TARGET, 0)
        EngineRuntime.get(ctx).clearLeft(TARGET)
        runBlocking { db.restrictedApps().upsert(rule) }

        // 4. 멈칫으로 돌아와서 탭과 화면을 모두 열어 봐요(꺼지지 않는지)
        Thread.sleep(3_000)
        openMumchit()
        tap(s(R.string.tab_records))
        shot("records")
        tap(settingsLabel)                             // AppHistory
        waitText(ctx.getString(app.mumchit.feature.home.R.string.outcome_gave_up))
        shot("app_history")
        back()
        waitText(ctx.getString(app.mumchit.feature.home.R.string.records_together))
        tap(ctx.getString(app.mumchit.feature.home.R.string.records_together))
        tap(ctx.getString(app.mumchit.feature.home.R.string.records_solo))

        tap(s(R.string.tab_sentences))
        waitText(s(Sen.string.preview_next))
        shot("sentences")
        scrollTo(s(Sen.string.write_short))
        tap(s(Sen.string.write_short))                 // SentenceWrite
        waitText(s(Sen.string.write_bubble))
        shot("sentence_write")
        back()
        waitText(s(R.string.tab_friends))
        scrollTo(s(Sen.string.preview_next), up = true)
        for (pack in (SentencePackId.available(AppLanguage.of(ctx)) - SentencePackId.BASIC).map { it.nameRes }) {
            scrollTo(s(pack))
            tap(s(pack))                                // PackDetail
            waitText(s(Sen.string.pack_show))
            shot("pack")
            back()
            waitText(s(R.string.tab_friends))           // 탭이 보이는 화면으로 돌아왔는지
        }

        tap(s(R.string.tab_friends))                   // 로그인 전 같이 탭
        shot("friend_start")
        // 한 단계 들어간 화면에서는 하단 탭이 없고, 돌아오면 다시 보여요
        val under14 = s(app.mumchit.feature.account.R.string.under14_link)
        scrollTo(under14)
        tap(under14)                                   // GuardianAsk, 영어는 Under14
        val english = app.mumchit.core.data.AppLanguage.of(ctx) == app.mumchit.core.data.AppLanguage.ENGLISH
        waitText(s(if (english) app.mumchit.feature.account.R.string.under14_title else app.mumchit.feature.account.R.string.guardian_ask_title))
        shot("guardian_ask")
        assertTrue("들어간 화면에는 하단 탭이 없어야 해요", device.wait(Until.gone(By.text(s(R.string.tab_home))), 5_000))
        back()
        waitText(s(R.string.tab_home))
        tap(s(R.string.tab_home))
        // 홈의 날짜는 횟수와 같은 하루예요. 하루 시작 시간 전이면 아직 어제 날짜예요.
        waitText(AppLanguage.date(ctx, "MMMMEEEEd", kotlinx.datetime.LocalDate.parse(EngineRuntime.get(ctx).todayKey())))
        shot("home")
        // 잠시 쉬기: 고른 시간과 직접 쓴 이유가 기록 탭에 보여요
        val homeText = app.mumchit.feature.home.R.string.pause
        tap(s(homeText))
        val hour = s(app.mumchit.feature.home.R.string.pause_1h)
        tap(hour)
        writeReason("eye break")
        shot("snooze_sheet")
        device.pressEnter()
        Thread.sleep(1_000)
        tap(s(app.mumchit.feature.home.R.string.pause_confirm, hour))
        waitText(s(app.mumchit.feature.home.R.string.paused_title))
        val snooze = runBlocking { MumchitDatabase.get(ctx).snoozes().all() }.last()
        assertTrue("고른 시간과 이유가 남아야 해요: $snooze", snooze.option == "1h" && snooze.reasonNote == "eye break" && snooze.until - snooze.startedAt == 3_600_000L)
        tap(s(app.mumchit.feature.home.R.string.resume))
        tap(s(R.string.tab_records))
        val reasonLine = s(app.mumchit.feature.home.R.string.history_reason, "eye break")
        scrollTo(reasonLine)
        waitText(reasonLine)
        shot("records_snooze")
        tap(s(R.string.tab_home))
        tap(settingsLabel)                             // AppRule
        shot("app_rule")
        val sentences = s(app.mumchit.feature.apps.R.string.opt_source)
        scrollTo(sentences)
        tap(sentences)                                 // OptSentences: 앱마다 뺄 문장 모음
        waitText(s(app.mumchit.feature.apps.R.string.opt_source_desc))
        shot("opt_sentences")
        back()
        back()
        waitText(s(R.string.tab_friends))
        tapDescription(ctx.getString(app.mumchit.feature.home.R.string.settings))
        shot("settings")
        val settingsAnchor = ctx.getString(app.mumchit.feature.settings.R.string.day_start)
        // 줄을 누르고, 들어간 화면의 글자를 확인하고, 뒤로 가기로 설정에 돌아왔는지까지 봐요
        for ((row, mark) in listOf(
            app.mumchit.feature.settings.R.string.plus_row to app.mumchit.feature.account.R.string.plus_group_detail,
            app.mumchit.feature.settings.R.string.battery_guide_row to app.mumchit.feature.settings.R.string.battery_my_phone,
            app.mumchit.feature.settings.R.string.terms_title to app.mumchit.feature.settings.R.string.terms_privacy,
            app.mumchit.feature.settings.R.string.support_title to app.mumchit.feature.settings.R.string.faq,
        )) {
            scrollTo(s(row))
            tap(s(row))
            waitText(s(mark))
            shot("settings_detail")
            if (row == Set.string.support_title) {     // 문의 항목 고르기
                tap(s(Set.string.support_mail))
                waitText(s(Set.string.support_topic_idea))
                shot("support_topic")
                back()
                waitText(s(mark))
            }
            back()
            scrollTo(settingsAnchor, up = true)
            waitText(settingsAnchor)
        }
        // 기록 초기화: 확인 문구를 똑같이 써야 지워져요(로그인 전이라 닉네임 대신 문구예요)
        fun records() = runBlocking { MumchitDatabase.get(ctx).attempts().forApp(TARGET, today, today) }.size
        val phrase = s(Set.string.reset_phrase)
        scrollTo(s(Set.string.reset))
        tap(s(Set.string.reset))
        waitText(s(Set.string.reset_q))
        shot("reset")
        back()                                         // 시스템 뒤로 가기는 설정으로 돌아와요
        tap(s(Set.string.reset))
        waitText(s(Set.string.reset_q))
        val field = By.clazz("android.widget.EditText")
        for (i in 1 until phrase.length) typeUpTo(field, phrase.take(i))
        tap(s(Set.string.reset_confirm))
        assertTrue("다 쓰기 전에는 지워지지 않아야 해요", records() > 0)
        typeUpTo(field, phrase)
        shot("reset_typed")
        tap(s(Set.string.reset_confirm))
        waitText(s(Set.string.reset))
        val cleared = System.currentTimeMillis() + 5_000
        while (records() > 0 && System.currentTimeMillis() < cleared) Thread.sleep(200)
        assertTrue("문구를 다 쓰면 기록이 지워져야 해요", records() == 0)
        // 하루 시작 시간: 직접 정하기에서 30분 늦추고 저장
        runCatching { UiScrollable(UiSelector().scrollable(true)).scrollToBeginning(10) }
        runCatching { UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView(ctx.getString(app.mumchit.feature.settings.R.string.day_start)) }
        tap(ctx.getString(app.mumchit.feature.settings.R.string.day_start))
        tap(ctx.getString(app.mumchit.core.design.R.string.day_start_custom))
        shot("day_start")
        tapDescription(ctx.getString(app.mumchit.core.design.R.string.step_later))
        tap(ctx.getString(app.mumchit.feature.settings.R.string.save))
        waitText(ctx.getString(app.mumchit.core.design.R.string.am_hour_half, 4))
    }
}
