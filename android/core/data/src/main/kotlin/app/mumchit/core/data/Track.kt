package app.mumchit.core.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.Executors

/**
 * 이용 기록 남기기. 휴대폰에 모아 두기만 하고 네트워크를 부르지 않아요(보내는 건 core/account의 EventUpload).
 * 어느 스레드에서 불러도 바로 돌아오고, 실패해도 멈칫에 영향을 주지 않아요.
 *
 * - 앱 이용 기록: 기본으로 남기고 설정에서 끌 수 있어요.
 * - 멈칫 화면 기록([Event.pause]): 접근성 안내에서 동의한 뒤에만 남겨요.
 * - 끄면 휴대폰에 모아 둔 것을 지우고, 서버에 보낸 것도 지워 달라고 해요.
 */
object Track {
    /** blocked: 만 14세(일본판 16세) 미만으로 알려 준 휴대폰. 남기지 않고, 설정에도 보이지 않아요. */
    data class Sharing(val basic: Boolean = true, val pause: Boolean = false, val blocked: Boolean = false)

    /** 서버에 지워 달라고 할 것. pauseOnly면 멈칫 화면 기록만이에요. */
    data class Forget(val install: String, val pauseOnly: Boolean)

    data class Batch(val install: String, val events: List<EventEntity>)

    private const val SESSION_GAP_MS = 30 * 60_000L
    private const val KEEP = 2_000

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "track").apply { isDaemon = true } }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + thread + CoroutineExceptionHandler { _, e ->
        context?.let { CrashLog.write(it, "track", e) }
    })

    @Volatile private var context: Context? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var dao: EventDao
    private var app = ""

    private val _sharing = MutableStateFlow(Sharing())
    val sharing: StateFlow<Sharing> = _sharing

    // 아래 값은 track 스레드에서만 읽고 써요.
    private var session: String? = null
    private var lastUi = 0L
    private var lastScreen: String? = null

    fun init(c: Context) {
        if (context != null) return
        val appContext = c.applicationContext ?: c
        context = appContext
        scope.launch {
            prefs = appContext.getSharedPreferences("track", Context.MODE_PRIVATE)
            dao = EventDatabase.open(appContext).events()
            val debug = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            app = AppVersion.text(appContext) + if (debug) "-debug" else ""
            _sharing.value = Sharing(prefs.getBoolean("basic", true), prefs.getBoolean("pause", false), prefs.getBoolean("blocked", false))
        }
    }

    /** 앞에서 부른 순서대로 track 스레드에서 실행해요. init 전(테스트 등)에는 아무것도 하지 않아요. */
    private fun post(block: () -> Unit) {
        if (context != null) scope.launch { block() }
    }

    fun log(event: Event, vararg props: Pair<String, Any?>) {
        val at = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        post { write(event, props.toMap(), at, elapsed) }
    }

    /** 화면이 바뀌었을 때. name은 docs/screens.md의 이름이고, 라우트의 값 부분("AppRule/{pkg}")은 떼요. */
    fun screen(name: String) {
        val screen = name.substringBefore('/')
        val at = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        post {
            if (screen == lastScreen && !expired(elapsed)) return@post
            lastScreen = screen
            write(Event.SCREEN_VIEW, mapOf("screen" to screen), at, elapsed)
        }
    }

    /** 앱이 앞으로 나왔을 때. 권한 설정에 잠깐 다녀온 것은 세지 않아요. */
    fun open(from: String) {
        val at = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        post {
            if (!expired(elapsed) && from == "icon") return@post
            write(Event.APP_OPEN, mapOf("from" to from), at, elapsed)
            // 오래 쉬었다가 보던 화면으로 돌아온 경우예요. 화면이 그대로라 따로 알려 주는 곳이 없어요.
            lastScreen?.let { write(Event.SCREEN_VIEW, mapOf("screen" to it), at, elapsed) }
        }
    }

    /** 앱이 뒤로 갔을 때. 여기서부터 30분이 지나면 새로 쓴 것으로 봐요. */
    fun leave() {
        val elapsed = SystemClock.elapsedRealtime()
        post { lastUi = elapsed }
    }

    /** 권한이 지난번에 봤을 때와 달라졌으면 남겨요. */
    fun permissions(vararg now: Pair<String, Boolean>) {
        val at = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        post {
            for ((kind, on) in now) {
                val key = "perm_$kind"
                val known = prefs.contains(key)
                if (known && prefs.getBoolean(key, false) == on) continue
                prefs.edit().putBoolean(key, on).apply()
                if (known) write(Event.PERMISSION_CHANGE, mapOf("kind" to kind, "on" to on), at, elapsed)
            }
        }
    }

    /** 하루에 한 번([day]마다) 지금 상태. 이 기록이 끊기면 앱을 지웠거나 휴대폰이 멈칫을 멈춘 것으로 봐요. */
    fun daily(day: String, vararg state: Pair<String, Any?>) {
        val at = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        post {
            if (prefs.getString("daily", null) == day) return@post
            prefs.edit().putString("daily", day).apply()
            write(Event.DAILY_STATE, state.toMap(), at, elapsed)
        }
    }

    /** 앱 이용 기록 켜고 끄기. 끄면 멈칫 화면 기록도 함께 꺼져요. */
    fun setBasic(on: Boolean) = post {
        if (_sharing.value.blocked || _sharing.value.basic == on) return@post
        if (!on) forgetAll()
        save(Sharing(basic = on))
    }

    /** 멈칫 화면 기록 동의와 철회. from: disclosure(접근성 안내), settings */
    fun setPause(on: Boolean, from: String) = post {
        val s = _sharing.value
        if (s.blocked || !s.basic || s.pause == on) return@post
        save(s.copy(pause = on))
        if (!on) {
            dao.deleteNamed(Event.pauseKeys)
            forget(installId(), pauseOnly = true)
        }
        write(Event.USAGE_SHARE, mapOf("what" to "pause", "on" to on, "from" to from), System.currentTimeMillis(), SystemClock.elapsedRealtime())
    }

    /** 만 14세(일본판 16세) 미만이라고 알려 주면 그동안의 기록을 지우고 더 남기지 않아요. */
    fun stopForChild() = post {
        if (_sharing.value.blocked) return@post
        forgetAll()
        save(Sharing(basic = false, pause = false, blocked = true))
    }

    /** 탈퇴하며 이 휴대폰의 기록을 모두 지울 때. 다음에는 처음 온 휴대폰처럼 시작해요. */
    fun reset() = post {
        forgetAll()
        prefs.edit().remove("daily").apply()
        save(Sharing())
    }

    private fun expired(elapsed: Long) = session == null || elapsed - lastUi > SESSION_GAP_MS

    private fun write(event: Event, props: Map<String, Any?>, at: Long, elapsed: Long) {
        val s = _sharing.value
        if (s.blocked || !s.basic || (event.pause && !s.pause)) return
        if (!event.background) {
            if (expired(elapsed)) session = UUID.randomUUID().toString()
            lastUi = elapsed
        }
        dao.insert(EventEntity(id = UUID.randomUUID().toString(), name = event.key, at = at, session = session.takeIf { !event.background },
            app = app, lang = context?.let(AppLanguage::of).orEmpty(), props = event.clean(props).toString()))
        dao.trim(KEEP)
    }

    private fun save(s: Sharing) {
        prefs.edit().putBoolean("basic", s.basic).putBoolean("pause", s.pause).putBoolean("blocked", s.blocked).apply()
        _sharing.value = s
    }

    /** 이 휴대폰을 구분하는 임의의 값. 계정이나 기기 식별값과 상관없고, 기록을 끄면 버려요. */
    private fun installId(): String = prefs.getString("install", null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString("install", it).apply() }

    private fun forget(install: String, pauseOnly: Boolean) {
        val pending = prefs.getStringSet("forget", emptySet()).orEmpty()
        prefs.edit().putStringSet("forget", pending + if (pauseOnly) "$install:pause" else install).apply()
    }

    private fun forgetAll() {
        dao.clear()
        prefs.getString("install", null)?.let { forget(it, pauseOnly = false) }
        prefs.edit().remove("install").apply()
        session = null
    }

    // 보내기(EventUpload)가 쓰는 것 ------------------------------------------------

    suspend fun forgets(): List<Forget> = onThread(emptyList()) {
        prefs.getStringSet("forget", emptySet()).orEmpty().map { Forget(it.substringBefore(':'), it.endsWith(":pause")) }
    }

    suspend fun forgotten(f: Forget) = onThread(Unit) {
        val pending = prefs.getStringSet("forget", emptySet()).orEmpty()
        prefs.edit().putStringSet("forget", pending - if (f.pauseOnly) "${f.install}:pause" else f.install).apply()
    }

    /** 가장 오래된 것부터 [limit]개. [since]보다 앞선 기록은 보내지 않고 지워요. */
    suspend fun batch(limit: Int, since: Long): Batch? = onThread(null) {
        dao.deleteBefore(since)
        dao.oldest(limit).takeIf { it.isNotEmpty() }?.let { Batch(installId(), it) }
    }

    suspend fun sent(batch: Batch) = onThread(Unit) { dao.deleteUpTo(batch.events.last().seq) }

    private suspend fun <T> onThread(none: T, block: () -> T): T = if (context == null) none else withContext(thread) { block() }
}
