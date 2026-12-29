package app.mumchit.engine

import android.content.Context
import android.os.SystemClock
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Outcomes
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.model.TimeWindow
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.model.dayKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import java.util.UUID

/**
 * 엔진의 상태를 들고 있는 곳. 네트워크를 부르지 않아요.
 * 접근성 서비스와 멈칫 화면이 같은 인스턴스를 써요.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EngineRuntime private constructor(private val appContext: Context) {

    private val db = MumchitDatabase.get(appContext)
    private val settingsStore = SettingsStore(appContext)
    // 한 번의 판정 오류가 앱과 접근성 서비스를 함께 멈추지 않게 기록만 하고 넘어가요.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e ->
        app.mumchit.core.data.CrashLog.write(appContext, "engine", e)
    })

    private val apps = MutableStateFlow<Map<String, RestrictedAppEntity>>(emptyMap())
    private val windows = MutableStateFlow<Map<String, List<TimeWindow>>>(emptyMap())
    private val sentences = MutableStateFlow<List<SentenceEntity>>(emptyList())
    private val cheers = MutableStateFlow<List<app.mumchit.core.data.CheerCache>>(emptyList())
    /** 같은 문장이 연달아 나오지 않게 최근에 쓴 문장 몇 개를 기억해요(기능 명세 6.3). */
    private val recent = ArrayDeque<String>()
    private val settings = MutableStateFlow(Settings())
    private val mutex = Mutex()

    private var countsDay: String? = null
    private val counts = HashMap<Pair<String, Outcome>, Int>()
    /** 오늘 앱마다 쓴 시간(ms) */
    private val used = HashMap<String, Long>()
    private var session = SnapshotState.Session()
    private val repeat = RepeatGuard()

    /** 저장된 앱 목록, 시간대, 설정을 처음 읽었는지. 프로세스가 막 켜졌을 때 기본값으로 판정하지 않게 기다려요. */
    private val loading = List(3) { CompletableDeferred<Unit>() }
    private var prepared = false

    init {
        db.restrictedApps().observeAll().onEach { list -> apps.value = list.associateBy { it.pkg }; loading[0].complete(Unit) }.launchIn(scope)
        scope.launch {
            // 재부팅한 뒤 첫 판정 전에 쉬던 것을 이어 둬야 쉬는 중에 멈칫하지 않아요. 실패해도 설정은 읽어요.
            runCatching { settingsStore.continuePauseAfterReboot()?.let { onPauseContinued?.invoke(it) } }
            settingsStore.settings.collect { settings.value = it; loading[1].complete(Unit) }
        }
        db.timeWindows().observeAll().onEach { list -> windows.value = list.groupBy({ it.pkg }, { it.toModel() }); loading[2].complete(Unit) }.launchIn(scope)
        db.sentences().observeAll().onEach { sentences.value = it }.launchIn(scope)
        settingsStore.cheers.onEach { cheers.value = it }.launchIn(scope)
        // 멈칫 화면이 뜰 때 파일을 읽느라 늦지 않게 미리 불러 둬요.
        scope.launch { SentenceBook.get(appContext) }
        // 나간 뒤 1분을 기다리는 사이에 앱이 꺼졌던 시도도 여기서 정해요.
        scope.launch { settleLeft() }
    }

    /** 멈칫 화면에서 나간 뒤 다시 열지 않은 시도를 참음으로 바꿔요. 판정을 기다리게 하지 않으려고 따로 돌려요. */
    private suspend fun settleLeft() {
        if (db.attempts().settleLeft(System.currentTimeMillis(), Outcomes.AWAY_MS) > 0) mutex.withLock { countsDay = null }
    }

    fun now() = Now(wallMs = System.currentTimeMillis(), elapsedMs = SystemClock.elapsedRealtime())

    /** 오늘 날짜 키. 화면을 켜 둔 채로 하루가 바뀌거나 하루 시작 시간을 바꿔도 따라가요. */
    val todayKeys: Flow<String> = settings.flatMapLatest {
        flow { while (true) { emit(todayKey()); delay(DAY_CHECK_MS) } }
    }.distinctUntilChanged()

    fun todayKey(): String {
        val s = settings.value
        return dayKey(Clock.System.now(), TimeZone.of(s.zoneId), s.dayStartMin).toString()
    }

    fun label(pkg: String): String = apps.value[pkg]?.label ?: pkg
    fun app(pkg: String): RestrictedAppEntity? = apps.value[pkg]

    /** 이 프로세스에서 처음 판정하기 전에 한 번. 읽기가 늦어도 멈칫이 멈추지 않게 기다리는 시간에 끝을 둬요. */
    private suspend fun prepare() {
        if (prepared) return
        withTimeoutOrNull(LOAD_WAIT_MS) { loading.awaitAll() }
        db.attempts().closePending()
        prepared = true
    }

    /** 오늘 날짜 키가 바뀌었으면 시도 수를 DB에서 다시 읽어요. 하루 경계에서 되돌리는 작업이 따로 필요 없어요. */
    private suspend fun ensureCounts(): String {
        prepare()
        val key = todayKey()
        if (countsDay != key) {
            counts.clear()
            db.attempts().countsForDay(key).forEach { c ->
                val outcome = runCatching { Outcome.valueOf(c.outcome) }.getOrNull() ?: return@forEach
                counts[c.pkg to outcome] = c.n
            }
            used.clear()
            db.usage().forDay(key).forEach { used[it.pkg] = it.ms }
            countsDay = key
        }
        return key
    }

    /** 기록을 바꾼 뒤(백업 불러오기, 초기화) 오늘 숫자를 다시 읽게 해요. */
    suspend fun invalidateCounts() = mutex.withLock {
        countsDay = null
        repeat.clear()
    }

    suspend fun decideFor(pkg: String): Decision = mutex.withLock {
        ensureCounts()
        val n = now()
        val s = snapshot()
        val d = decide(pkg, n, s)
        // 제한한 앱만 판정 이유를 남겨요. 다른 앱은 이름도 남기지 않아요.
        if (d != Decision.Ignore) {
            app.mumchit.core.data.DiagLog.add(appContext, buildString {
                append(pkg).append(" -> ").append(d)
                append(" | grace=").append(s.withinReentryGrace(pkg, n))
                append(" pass=").append(s.passActive(pkg, n))
                append(" outside=").append(s.outsideWindow(pkg, n))
                append(" pause=").append(s.pauseActive(pkg, n))
                append(" unlock=").append(s.unlockActive(pkg, n))
                append(" free=").append(s.freeOpensLeft(pkg, n))
                s.timeLeftMs(pkg)?.let { append(" timeLeftSec=").append(it / 1_000) }
            })
        }
        d
    }

    /** 결과가 바로 정해지는 시도(그냥 열기, 시간대 밖 등)를 기록해요. */
    suspend fun record(pkg: String, outcome: Outcome, method: Method? = null): String = mutex.withLock {
        insert(pkg, outcome, method).also {
            Track.log(Event.LIMITED_OPEN, "how" to outcome.name, "nth" to triesToday(pkg), "challenge" to (pkg in settings.value.challengeApps))
        }
    }

    /** 이용 기록에 남길 순서. 고르지 않고 나간 것도 세서 화면에 쓰는 숫자([today])보다 클 수 있어요. 부르기 전에 오늘 숫자를 읽어 둬야 해요. */
    private fun triesToday(pkg: String) = Outcome.entries.sumOf { counts[pkg to it] ?: 0 }

    /** 멈칫 화면을 띄울 시도. 고르지 않은 화면이 곧바로 다시 뜨는 것이면 새로 세지 않고 그 시도를 이어 가요. */
    suspend fun beginIntervention(pkg: String, method: Method): RepeatGuard.Attempt = mutex.withLock {
        val now = SystemClock.elapsedRealtime()
        repeat.resume(pkg, now)?.also {
            // 다시 고르는 중이라 나간 것이 아니에요.
            if (db.attempts().reopen(it.id) > 0) countsDay = null
            app.mumchit.core.data.DiagLog.add(appContext, "$pkg same attempt")
        }
            ?: RepeatGuard.Attempt(insert(pkg, Outcome.PENDING, method), pkg, method).also {
                repeat.onRecorded(it, now)
                Track.log(Event.INTERVENTION_SHOWN, "attempt" to short(it.id), "method" to method.name, "nth" to triesToday(pkg),
                    "challenge" to (pkg in settings.value.challengeApps))
            }
    }

    fun onInterventionHidden(pkg: String) = repeat.onHidden(pkg, SystemClock.elapsedRealtime())

    private suspend fun insert(pkg: String, outcome: Outcome, method: Method?): String {
        val key = ensureCounts()
        val id = UUID.randomUUID().toString()
        db.attempts().insert(
            AttemptEntity(id = id, pkg = pkg, startedAt = System.currentTimeMillis(), dayKey = key,
                outcome = outcome.name, method = method?.name),
        )
        counts[pkg to outcome] = (counts[pkg to outcome] ?: 0) + 1
        return id
    }

    /** 멈칫 화면의 결과로 시도를 고쳐요. 나갔다가 이어 간 시도는 LEFT에서 고른 결과로 바뀌어요. */
    suspend fun finish(id: String, pkg: String, outcome: Outcome, durationMs: Long, minutes: Int? = null, reason: Reason? = null) = mutex.withLock {
        val key = ensureCounts()
        val before = db.attempts().byId(id) ?: return@withLock
        repeat.onFinished(id, outcome, SystemClock.elapsedRealtime())
        // 늦게 끝난 화면의 "나감"이 이미 고른 결과를 덮지 않게 해요.
        if (outcome == Outcome.LEFT && before.outcome != Outcome.PENDING.name) return@withLock
        // 이어 간 시도는 화면이 여러 번 떴어요. 나간 시각을 알 수 있게 시작부터 재요.
        val left = outcome == Outcome.LEFT
        db.attempts().finish(id, outcome.name, if (left) (System.currentTimeMillis() - before.startedAt).coerceAtLeast(0) else durationMs)
        if (left) scope.launch { delay(Outcomes.AWAY_MS + SETTLE_SLACK_MS); settleLeft() }
        if (minutes != null || reason != null) db.attempts().setDetail(id, reason?.key, reason?.savedNote, minutes)
        // 이유는 급한 일로 열 때 고른 키만 남겨요. 직접 쓴 글은 넣지 않아요.
        Track.log(Event.INTERVENTION_RESULT, "attempt" to short(id), "method" to before.method, "outcome" to outcome.name, "seconds" to durationMs / 1000,
            "minutes" to minutes, "reason" to reason?.key?.takeIf { outcome == Outcome.EMERGENCY }, "challenge" to (pkg in settings.value.challengeApps))
        // 하루 시작 시간을 넘겨서 고른 시도는 어제 기록이라 오늘 숫자를 바꾸지 않아요.
        if (before.dayKey != key) return@withLock
        val old = pkg to Outcome.valueOf(before.outcome)
        counts[old] = ((counts[old] ?: 1) - 1).coerceAtLeast(0)
        counts[pkg to outcome] = (counts[pkg to outcome] ?: 0) + 1
    }

    private fun snapshot() = SnapshotState(apps.value, counts.toMap(), session, settings.value.pause, windows.value, settings.value.zoneId, settings.value.challengeApps, settings.value.unlockGrants, used.toMap())

    /** 멈칫 화면에 쓸 문장과 명상 길이. 많이 열수록 길어지는 단계를 반영해요. */
    data class Task(val sentences: List<BookSentence>, val meditationSec: Int, val cheer: app.mumchit.core.data.CheerCache? = null)

    suspend fun taskFor(pkg: String): Task = mutex.withLock {
        ensureCounts()
        val a = apps.value[pkg]
        val book = SentenceBook.get(appContext)
        val step = Escalation.step(snapshot().interventionsToday(pkg), a?.escalate ?: false)
        val on = SentencePackId.enabled(settings.value.sentencePacks, apps.value.values, AppLanguage.of(appContext)) - a?.packsOffSet.orEmpty()
        val pools = SentencePick.pools(pkg, sentences.value, book.sentences(on).map { it.text }, book[SentencePackId.BASIC].map { it.text })
        val meditation = Escalation.meditationSec(a?.meditationSec ?: 60, step)
        // 도전 중인 앱이면 친구 응원도 번갈아 나와요. 한 문장만 쓰는 단계에서만 섞어요.
        val cheerPool = if (pkg in settings.value.challengeApps && step == 0) cheers.value.filter { it.text !in recent } else emptyList()
        val useCheer = cheerPool.isNotEmpty() && kotlin.random.Random.nextInt(pools.size + 1) == 0
        if (useCheer) {
            val c = cheerPool.random()
            rememberSentence(c.text)
            return@withLock Task(sentences = listOf(BookSentence(c.text)), meditationSec = meditation, cheer = c)
        }
        val count = Escalation.sentenceCount(step)
        val picked = SentencePick.pick(SentencePick.fresh(pools, recent, count), count)
        picked.forEach(::rememberSentence)
        Task(sentences = picked.map { book.find(it) ?: BookSentence(it) }, meditationSec = meditation)
    }

    private fun rememberSentence(text: String) {
        recent.addLast(text)
        while (recent.size > 3) recent.removeFirst()
    }

    /** 멈칫 화면 더보기: 이 응원 숨기기 */
    fun hideCheer(id: String) { Track.log(Event.CHEER_ACTION, "what" to "hide"); scope.launch { settingsStore.hideCheer(id) } }

    /** 멈칫 화면 더보기: 신고하기. 기기에 모아 두고 계정 모듈이 보내요. */
    fun reportCheer(c: app.mumchit.core.data.CheerCache) { Track.log(Event.CHEER_ACTION, "what" to "report"); scope.launch { settingsStore.queueCheerReport(c.id, c.fromId) } }

    /** 앱을 쓴 시간을 오늘에 더하고, 정한 시간 중 남은 시간을 돌려줘요. 시간 규칙이 아니거나 지금 시간을 세지 않으면 null */
    suspend fun addUsage(pkg: String, ms: Long): Long? = mutex.withLock {
        val key = ensureCounts()
        if (!snapshot().countsTime(pkg, now())) return@withLock null
        if (ms > 0) {
            db.usage().add(pkg, key, ms)
            used[pkg] = (used[pkg] ?: 0) + ms
        }
        snapshot().timeLeftMs(pkg)
    }

    fun freeOpensLeftNow(pkg: String): Int = snapshot().freeOpensLeft(pkg, now())

    /** 멈칫 화면에 보여줄 오늘 숫자. 시도 = 참음 + 열림이라 지금 떠 있는 멈칫 화면은 아직 들어가지 않아요. */
    data class Today(val attempts: Int, val gaveUp: Int, val opened: Int, val emergencyLeft: Int, val emergencyPerDay: Int,
        val usedMs: Long = 0,
        /** 시간 규칙인 앱의 하루에 그냥 쓸 시간(분). 다른 규칙이면 null */
        val timeLimitMin: Int? = null)

    suspend fun today(pkg: String): Today = mutex.withLock {
        ensureCounts()
        fun n(o: Outcome) = counts[pkg to o] ?: 0
        val gaveUp = n(Outcome.GAVE_UP) + n(Outcome.STAYED_AWAY)
        val opened = listOf(Outcome.PASSED, Outcome.FREE_OPEN, Outcome.EMERGENCY, Outcome.PAUSED_OPEN, Outcome.UNLOCKED_OPEN, Outcome.OUTSIDE_WINDOW).sumOf { n(it) }
        val perDay = settings.value.emergencyPerDay
        // 급한 일 횟수는 앱마다가 아니라 하루 전체로 세요.
        val usedEmergency = counts.filterKeys { it.second == Outcome.EMERGENCY }.values.sum()
        Today(
            attempts = gaveUp + opened,
            gaveUp = gaveUp,
            opened = opened,
            emergencyLeft = (perDay - usedEmergency).coerceAtLeast(0),
            emergencyPerDay = perDay,
            usedMs = used[pkg] ?: 0,
            timeLimitMin = apps.value[pkg]?.takeIf { it.rule == RestrictedAppEntity.RULE_TIME }?.timeMin,
        )
    }

    fun grantPass(pkg: String, minutes: Int) {
        session = session.copy(passUntil = session.passUntil + (pkg to now().elapsedMs + minutes * 60_000L))
    }

    /** 잠시 쉬기나 허락으로 열린 앱이 그 이유로 더 열려 있을 수 있는 시간(ms). 끝을 모르는 이유면 null */
    fun basisLeftMs(pkg: String, basis: Outcome): Long? {
        val n = now()
        return when (basis) {
            Outcome.PAUSED_OPEN -> settings.value.pause?.leftMs(n.wallMs, n.elapsedMs) ?: 0
            Outcome.UNLOCKED_OPEN -> ((settings.value.unlockGrants[pkg] ?: 0) - n.wallMs).coerceAtLeast(0)
            else -> null
        }
    }

    fun passUntil(pkg: String): Long? = session.passUntil[pkg]

    fun markLeft(pkg: String) {
        session = session.copy(leftAt = session.leftAt + (pkg to now().elapsedMs))
    }

    fun clearLeft(pkg: String) {
        session = session.copy(leftAt = session.leftAt - pkg)
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    companion object {
        /** 이용 기록에서 한 시도의 기록끼리 잇는 값 */
        fun short(attemptId: String) = attemptId.take(8)

        private const val LOAD_WAIT_MS = 2_000L
        private const val SETTLE_SLACK_MS = 500L
        private const val DAY_CHECK_MS = 30_000L
        /** 재부팅한 뒤 쉬기를 이어 갔을 때. 사라진 "쉬는 중" 알림을 앱이 다시 띄워요. */
        @Volatile var onPauseContinued: ((app.mumchit.core.data.PauseState) -> Unit)? = null
        @Volatile private var instance: EngineRuntime? = null
        fun get(context: Context): EngineRuntime =
            instance ?: synchronized(this) {
                instance ?: EngineRuntime(context.applicationContext).also { instance = it }
            }
    }
}
