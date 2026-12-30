package app.mumchit

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.Member
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.design.MumchitTheme
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.InterventionActivity
import app.mumchit.engine.Method
import app.mumchit.engine.R
import app.mumchit.feature.sentences.R as SentencesR
import app.mumchit.feature.sentences.SentencesScreen
import app.mumchit.feature.account.ChallengeCard
import app.mumchit.feature.account.ChallengeDetailScreen
import app.mumchit.feature.account.ChallengeGatherScreen
import app.mumchit.feature.account.ChallengeJoinedScreen
import app.mumchit.feature.account.FriendStartScreen
import app.mumchit.feature.account.FriendsHomeActions
import app.mumchit.feature.account.FriendsHomeScreen
import app.mumchit.feature.apps.AppRuleScreen
import app.mumchit.feature.home.RecordsScreen
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * 스토어 이미지에 쓸 실제 화면을 앱 언어별로 찍어요. 기록과 상대는 예시 값이고, 화면은 앱 코드를 그대로 띄워요.
 * store-shots 작업이 이 파일을 androidTest로 옮겨서 돌려요. 평소 E2E에는 들어가지 않아요.
 */
@RunWith(AndroidJUnit4::class)
// 찍는 순서를 늘 같게 해요. 멈칫 화면(intervention)이 맨 먼저예요.
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StoreShotsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    private class Sample(val app: String, val line: String, val half: String, val me: String, val friend: String, val bet: String, val more: List<String>, val apps: List<String>)

    private val sample = when (InstrumentationRegistry.getArguments().getString("language")) {
        "ko" -> Sample("SNS", "지금 이걸 열면 30분이 사라져", "지금 이걸 열면", "나", "민지", "커피 사기", listOf("지훈", "서연", "하준"), listOf("SNS", "동영상", "게임"))
        "ja" -> Sample("SNS", "今これを開いたら30分が消える", "今これを開いたら", "わたし", "さくら", "コーヒーをおごる", listOf("はると", "ゆい", "そうた"), listOf("SNS", "動画", "ゲーム"))
        else -> Sample("social media", "Open this and 30 minutes are gone", "Open this and", "Me", "Emma", "Buy coffee", listOf("Noah", "Mia", "Liam"), listOf("Social media", "Videos", "Games"))
    }

    /** 에뮬레이터의 "Pixel Launcher isn't responding" 창이 화면을 가리면 닫아요. */
    @Before fun closeSystemDialog() {
        device.findObject(By.res("android", "aerr_close"))?.click()
    }

    private fun shot(name: String) {
        closeSystemDialog()
        device.waitForIdle(); Thread.sleep(1_500)
        device.executeShellCommand("screencap -p /data/local/tmp/store_$name.png")
    }

    /** 멈칫 화면은 다른 앱이 앞에 나오면 닫혀요. 에뮬레이터의 다른 앱이 끼어들면 처음부터 다시 찍어요. */
    private fun retry(name: String, screens: () -> Unit) {
        for (left in 2 downTo 0) {
            try {
                return screens()
            } catch (e: Throwable) {
                shot("fail_${name}_$left")
                if (left == 0) throw e
                device.pressHome()
                Thread.sleep(6_000)
            }
        }
    }

    private val pkg = "example.video"

    /** 책 속 문장과 따라 쓰는 중인 앞부분. engine의 classics.txt에 있는 글과 똑같아야 해요. */
    private val classic = when (InstrumentationRegistry.getArguments().getString("language")) {
        "ko" -> "어제도 가고 오늘도 갈 나의 길 새로운 길" to "어제도 가고 오늘도"
        "ja" -> "雨ニモマケズ　風ニモマケズ" to "雨ニモマケズ"
        else -> "Nothing can bring you peace but yourself." to "Nothing can bring"
    }

    private fun sampleApp(meditationSec: Int = 60, line: String = sample.line) = runBlocking {
        val db = MumchitDatabase.get(ctx)
        val day = EngineRuntime.get(ctx).todayKey()
        db.attempts().deleteAll()
        db.restrictedApps().deleteAll()
        db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = sample.app, rule = RestrictedAppEntity.RULE_EVERY, meditationSec = meditationSec,
            escalate = false, packsOff = SentencePackId.entries.joinToString(",") { it.key }))
        db.sentences().upsert(SentenceEntity("store", line))
        listOf("GAVE_UP", "PASSED", "GAVE_UP", "GAVE_UP", "PENDING").forEachIndexed { i, o ->
            db.attempts().insert(AttemptEntity("store$i", pkg, System.currentTimeMillis() - (5 - i) * 60_000L, day, o))
        }
    }

    private fun openPause(method: Method) {
        Thread.sleep(2_000)
        ctx.startActivity(InterventionActivity.intent(ctx, pkg, null, method, timeUp = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor(R.string.give_up, 20_000)
    }

    private fun openAnyway() {
        tap(R.string.open_anyway)
        tap(R.string.open_reason_next)
    }

    @Test fun intervention() = retry("typing") {
        sampleApp()
        openPause(Method.TYPING)
        shot("entry")
        openAnyway()
        waitFor(R.string.typing_done)
        shot("typing")
        // 한 글자씩 따라 쓰는 중인 모습
        type(sample.half)
        shot("typing_half")
        device.pressHome()
        // 책 속 문장을 따라 쓰는 모습. 같은 글이 문장 모음에 있으면 작가와 작품이 함께 나와요.
        val (line, half) = classic
        sampleApp(line = line)
        openPause(Method.TYPING)
        openAnyway()
        waitFor(R.string.typing_done)
        type(half)
        shot("classic")
        device.pressHome()
    }

    /** 1분 명상과 쓸 시간 고르기. 쓸 시간은 명상을 1초로 줄여서 끝낸 뒤에 찍어요. */
    @Test fun meditationAndTime() = retry("meditation") {
        sampleApp()
        openPause(Method.MEDITATION)
        openAnyway()
        waitFor(R.string.meditation_wait)
        shot("meditation")
        device.pressHome()
        sampleApp(meditationSec = 1)
        openPause(Method.MEDITATION)
        openAnyway()
        tap(R.string.meditation_done)
        waitFor(R.string.time_select_title)
        shot("time")
        device.pressHome()
    }

    /** 화면에 보이는 언어의 문구. 앱 컨텍스트는 도중에 휴대폰 언어로 돌아갈 수 있어서 언어를 직접 정해요. */
    private val texts = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply {
        setLocale(Locale.forLanguageTag(InstrumentationRegistry.getArguments().getString("language") ?: "en"))
    })

    /** 느린 에뮬레이터에서는 화면이 바뀌어도 UiAutomator가 전에 읽은 내용을 그대로 줄 때가 있어요. 볼 때마다 새로 읽어요. */
    private fun until(timeout: Long, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeout
        while (true) {
            instrumentation.uiAutomation.run { serviceInfo = serviceInfo } // 읽어 둔 화면을 비워요
            if (runCatching(check).getOrDefault(false)) return true
            if (System.currentTimeMillis() > end) return false
            Thread.sleep(200)
        }
    }

    private fun waitFor(text: Int, timeout: Long = 10_000) =
        assertTrue(texts.getString(text), until(timeout) { device.hasObject(By.text(texts.getString(text))) })

    /** [text]를 한 글자씩 써요. 화면에 나오기 전에 다음 글자를 넣으면 앱이 붙여넣기로 보고 받지 않아요. */
    private fun type(text: String) {
        for (i in 1..text.length) {
            val typed = text.take(i)
            val shown = (1..3).any {
                runCatching { device.findObject(By.clazz("android.widget.EditText")).text = typed }
                until(2_000) { device.hasObject(By.clazz("android.widget.EditText").text(typed)) }
            }
            if (!shown) throw AssertionError("'$typed'까지 쓰지 못했어요\n" + java.io.ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
                .lines().filter { "EditText" in it || Regex("text=\"[^\"]").containsMatchIn(it) }.joinToString("\n") { it.trim().take(300) }.take(4_000))
        }
    }

    /** 누른 것이 사라질 때까지 눌러요. 느린 에뮬레이터는 한 번 누른 것을 놓치기도 해요. */
    private fun tap(text: Int) {
        val button = By.text(texts.getString(text))
        waitFor(text)
        repeat(3) {
            runCatching { device.findObject(button)?.click() }
            if (until(3_000) { !device.hasObject(button) }) return
        }
    }

    /** 앱 규칙, 기록, 문장. 최근 7일 동안 조금씩 덜 연 예시 기록을 넣어요. */
    @Test fun ruleAndRecords() {
        val today = LocalDate.parse(EngineRuntime.get(ctx).todayKey())
        val pkgs = listOf("example.shorts", "example.social", "example.game")
        // 날마다 (참음, 열림)
        val week = listOf(3 to 9, 4 to 8, 5 to 8, 6 to 6, 7 to 5, 8 to 4, 7 to 2)
        runBlocking {
            val db = MumchitDatabase.get(ctx)
            db.attempts().deleteAll()
            db.restrictedApps().deleteAll()
            db.sentences().deleteAll()
            texts.resources.getStringArray(SentencesR.array.sentence_suggestions).take(2).forEachIndexed { i, line -> db.sentences().upsert(SentenceEntity("mine$i", line)) }
            pkgs.forEachIndexed { i, pkg ->
                db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = sample.apps[i], method = RestrictedAppEntity.METHOD_BOTH, addedAt = i.toLong()))
            }
            week.forEachIndexed { d, (gaveUp, opened) ->
                val day = today.plus(DatePeriod(days = d - 6)).toString()
                (List(gaveUp) { "GAVE_UP" } + List(opened) { "PASSED" }).forEachIndexed { n, outcome ->
                    // 여섯 번 중 세 번은 첫 앱, 두 번은 둘째 앱, 한 번은 셋째 앱이에요.
                    db.attempts().insert(AttemptEntity("week$d-$n", pkgs[listOf(0, 1, 0, 2, 0, 1)[n % 6]], System.currentTimeMillis(), day, outcome))
                }
            }
        }
        val screens = listOf<Pair<String, @Composable () -> Unit>>(
            "rule" to { AppRuleScreen(pkgs[0], {}, {}, {}) },
            "records" to { RecordsScreen(together = {}) },
            "sentences" to { SentencesScreen(onAll = {}, onWrite = {}, onEdit = {}) },
        )
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            screens.forEach { (name, screen) ->
                s.onActivity { a -> a.setContent { MumchitTheme { Box(Modifier.fillMaxSize().statusBarsPadding()) { screen() } } } }
                if (name == "sentences") findBookSentence()
                shot(name)
            }
        }
    }

    /** 미리보기에 잘 알려진 작가의 문장이 나올 때까지 "다른 문장 보기"를 눌러요. 끝내 안 나오면 나온 문장 그대로 찍어요. */
    private fun findBookSentence() {
        val author = By.textContains(when (InstrumentationRegistry.getArguments().getString("language")) { "ko" -> "윤동주, "; "ja" -> "宮沢賢治『"; else -> "Jane Austen, " })
        val next = By.text(texts.getString(SentencesR.string.preview_next))
        repeat(150) {
            if (until(250) { device.hasObject(author) }) return
            runCatching { device.findObject(next)?.click() }
        }
    }

    /** 도전 화면들. store_<이름>.png로 남아요. 이미지에 쓰지 않는 화면도 세 언어에서 글이 잘리지 않는지 볼 수 있어요. */
    @Test fun together() {
        val today = LocalDate.parse(EngineRuntime.get(ctx).todayKey())
        val now = Clock.System.now()
        fun member(id: String, name: String, first: LocalDate, opens: List<Int>, rank: Int? = null, goal: Int? = null, accept: String = "accepted") =
            Member(id, name, "example.video", sample.app, goal, accept, false, rank, first, opens.withIndex().associate { (i, v) -> first.plus(DatePeriod(days = i)).toString() to v })
        fun challenge(status: String, days: Int, gone: Int, members: List<Member>, criterion: String = "fewer_opens", room: Boolean = false) =
            Challenge("store", if (members.size > 2) "group" else "duel", "me", days, criterion, sample.bet, status, false,
                now - (gone * 24).hours, now + ((days - gone) * 24 - 6).hours, now - 400.hours, members, room)
        val live = today.plus(DatePeriod(days = -3))
        val ended = today.plus(DatePeriod(days = -7))
        val duel = challenge("active", 7, 3, listOf(member("me", sample.me, live, listOf(1, 0, 2, 0)), member("friend", sample.friend, live, listOf(2, 1, 1, 2))))
        val group = challenge("active", 7, 3, listOf(member("me", sample.me, live, listOf(2, 1, 1, 1)), member("friend", sample.friend, live, listOf(1, 0, 1, 1)),
            member("c", sample.more[0], live, listOf(2, 2, 1, 1)), member("d", sample.more[1], live, listOf(3, 2, 2, 2)), member("e", sample.more[2], live, listOf(4, 3, 3, 2))))
        val won = challenge("finished", 7, 7, listOf(member("me", sample.me, ended, listOf(1, 0, 1, 0, 2, 1, 0), 1), member("friend", sample.friend, ended, listOf(2, 1, 0, 1, 1, 2, 1), 2)))
        val lost = challenge("finished", 14, 14, listOf(member("me", sample.me, ended, List(14) { 3 + it % 4 }, 2, goal = 4), member("friend", sample.friend, ended, List(14) { it % 4 }, 1, goal = 2)), "goal_days")
        // 스토어 이미지에 쓰는 화면이라 내가 1등이에요.
        val groupWon = group.copy(status = "finished", members = group.members.mapIndexed { i, m -> m.copy(rank = i + 1, days = group.members[listOf(1, 0, 2, 3, 4)[i]].days) })
        val waiting = duel.copy(status = "waiting", startsAt = now + 9.hours, members = duel.members.map { it.copy(days = emptyMap()) })
        val gather = group.copy(status = "sent", room = true, members = group.members.take(4).mapIndexed { i, m -> m.copy(days = emptyMap(), accept = if (i == 3) "pending" else "accepted") })
        val screens = listOf<Pair<String, @Composable () -> Unit>>(
            "challenge" to { Detail(duel) }, "result" to { Detail(won) }, "group" to { Detail(group) }, "result_lose" to { Detail(lost) },
            "result_group" to { Detail(groupWon) }, "waiting" to { Detail(waiting) },
            "gather" to { ChallengeGatherScreen(gather, "me", {}, {}, {}) }, "joined" to { ChallengeJoinedScreen(gather.copy(creatorId = "friend"), "me") {} },
            "start" to { FriendStartScreen(null, {}) {} }, "tab" to { FriendsHomeScreen(FriendsHomeActions({}, {}, {})) },
            "cards" to {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { listOf(duel, group, waiting).forEach { ChallengeCard(it, "me", {}) } }
            },
        )
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            screens.forEach { (name, screen) ->
                s.onActivity { a -> a.setContent { MumchitTheme { screen() } } }
                shot(name)
            }
        }
    }

    @Composable
    private fun Detail(c: Challenge) = ChallengeDetailScreen(c, "me", onBack = {}, onCheer = {}, onAgain = {}, onChanged = {})
}
