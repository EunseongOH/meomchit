package app.mumchit.engine

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import app.mumchit.core.data.TimeLimit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 앞에 나온 앱의 패키지 이름만 읽어요. 화면 내용은 읽지 않고, 사용자 대신 누르는 동작도 하지 않아요.
 * 개발 스펙 4.1, 4.2.
 */
class MumchitAccessibilityService : AccessibilityService() {

    private val localized by lazy { app.mumchit.core.data.AppLocale.LocalizedResources(baseContext) }

    override fun getResources(): android.content.res.Resources = super.getResources().let { if (baseContext == null) it else localized.get(it) }

    private lateinit var runtime: EngineRuntime
    private val main = Handler(Looper.getMainLooper())

    private val tracker = ForegroundTracker(onLeft = { runtime.markLeft(it) })

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                tracker.onScreenOff()
                return syncUsage()
            }
            keyboards = readKeyboards() // 그사이 새 키보드를 설치했을 수 있어요
            judgeSkippedLater()
        }
    }

    /** 화면이 꺼졌거나 잠긴 동안 신호를 보내서 판정을 미뤄 둔 앱 */
    private var skipped: String? = null

    /** 멈칫 화면이 나왔는지 보는 예약을 한꺼번에 지울 때 쓰는 표시 */
    private val showCheck = Any()

    /** 쉬는 시간이나 허락받은 시간이 끝났는지 보는 예약을 지울 때 쓰는 표시 */
    private val basisCheck = Any()
    private val meter = UsageMeter()
    private val usageTick = Runnable { tickUsage() }
    /** 남은 시간을 미리 알려 준 날. 앱마다 하루에 한 번만 알려요. */
    private val warnedOn = HashMap<String, String>()

    private val passToast by lazy { PassToast(this) }

    /** 키보드 창도 앱이 바뀐 것처럼 신호가 와요. 키보드는 앞에 나온 앱으로 보지 않아요. */
    private var keyboards: Set<String> = emptySet()

    override fun onServiceConnected() {
        runtime = EngineRuntime.get(this)
        instance = this
        ContextCompat.registerReceiver(this, screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT) // 잠금을 풀었을 때
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        keyboards = readKeyboards()
        app.mumchit.core.data.DiagLog.add(this, "service connected ${app.mumchit.core.data.AppVersion.text(this)}")
        PermissionWatch.onAccessibilityConnected(this)
    }

    private fun readKeyboards(): Set<String> = runCatching {
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            .enabledInputMethodList.map { it.packageName }.toSet()
    }.getOrDefault(keyboards)

    override fun onUnbind(intent: Intent?): Boolean {
        app.mumchit.core.data.DiagLog.add(this, "service unbind")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        main.removeCallbacks(usageTick)
        meter.switchTo(null, SystemClock.elapsedRealtime())?.let(::saveUsage)
        main.removeCallbacksAndMessages(showCheck)
        main.removeCallbacksAndMessages(basisCheck)
        main.removeCallbacks(judgeSkipped)
        runCatching { unregisterReceiver(screen) } // 연결되기 전에 끝나면 등록한 적이 없어요
        app.mumchit.core.data.DiagLog.add(this, "service destroyed")
        passToast.remove()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::runtime.isInitialized) runtime = EngineRuntime.get(this)
        try {
            handle(event)
        } catch (e: Exception) {
            app.mumchit.core.data.CrashLog.write(this, "accessibility", e)
        }
    }

    private fun handle(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (coversApp(pkg, event.className)) {
            tracker.onAway()
            return syncUsage()
        }
        if (pkg == packageName || pkg in ignored || pkg in keyboards) return
        if (!usable()) {
            skipped = pkg
            return
        }
        skipped = null
        onForeground(pkg)
    }

    /** 판정하지 않지만 쓰던 앱을 가리는 화면. 알림 창과 쉼이 알림은 앱 위에 잠시 겹칠 뿐이라 빼요. */
    private fun coversApp(pkg: String, className: CharSequence?) =
        pkg == SETTINGS || pkg == packageName && className?.endsWith("Activity") == true

    /**
     * 화면이 켜져 있고 잠겨 있지 않은지. 꺼지거나 잠긴 동안에는 멈칫 화면이 뜨자마자 사라지고,
     * 그 뒤의 앱이 다시 신호를 보내서 끝없이 되풀이돼요.
     */
    private fun usable() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** 다시 쓸 수 있게 됐는데 새 신호가 오지 않으면, 미뤄 둔 앱을 판정해요. 다른 앱이 앞에 나오면 그 신호가 먼저 와요. */
    private val judgeSkipped = Runnable {
        val pkg = skipped ?: return@Runnable
        if (!usable()) return@Runnable
        skipped = null
        onForeground(pkg)
    }

    private fun judgeSkippedLater() {
        main.removeCallbacks(judgeSkipped)
        main.postDelayed(judgeSkipped, SKIPPED_CHECK_MS)
    }

    private fun onForeground(pkg: String) {
        when (tracker.onEvent(pkg, SystemClock.elapsedRealtime())) {
            ForegroundTracker.Action.IGNORE -> Unit
            ForegroundTracker.Action.JUDGE -> judge(pkg)
            ForegroundTracker.Action.RECHECK -> judge(pkg, recheck = true)
            ForegroundTracker.Action.TIME_UP -> showTimeUp(pkg)
        }
        syncUsage()
    }

    private fun judge(pkg: String, recheck: Boolean = false) {
        runtime.launch {
            val decision = runtime.decideFor(pkg)
            withContext(Dispatchers.Main) {
                if (tracker.current != pkg) return@withContext
                if (recheck) {
                    // 다시 보는 사이에 이미 멈칫했거나, 열린 이유가 그대로면 그냥 둬요.
                    if (!tracker.isOpen) return@withContext
                    if (tracker.stillAllowed(pkg, decision)) {
                        scheduleBasisCheck(pkg) // 그사이 끝나는 시각이 바뀌었을 수 있어요
                        return@withContext
                    }
                    // 쉬는 동안 재 둔 시간은 오늘 쓴 시간에 넣지 않고, 지금부터 다시 재요.
                    if (tracker.basis != null) meter.take(SystemClock.elapsedRealtime())
                    tracker.close()
                }
                act(pkg, decision)
            }
        }
    }

    private suspend fun act(pkg: String, decision: Decision) {
        passToast.hideUnlessFor(pkg)
        when (decision) {
            Decision.Ignore -> Unit
            is Decision.Allow -> {
                val until = runtime.passUntil(pkg)?.takeIf { it > SystemClock.elapsedRealtime() }
                tracker.onAllowed(pkg, decision.outcome, until)
                runtime.clearLeft(pkg)
                decision.outcome?.let { runtime.record(pkg, it) }
                if (decision.toast) showFreeToast(pkg)
                schedulePassCheck(pkg)
                scheduleBasisCheck(pkg)
                syncUsage()
                tickUsage() // 남은 시간에 맞춰 바로 예약해요
            }
            is Decision.Intervene -> {
                syncUsage()
                passToast.remove() // 멈칫 화면을 가리지 않게요
                val attempt = runtime.beginIntervention(pkg, decision.method)
                showIntervention(pkg, InterventionActivity.intent(this, pkg, attempt.id, attempt.method, timeUp = false))
            }
        }
    }

    /** 그냥 열었을 때 위쪽 알림. 남은 횟수나 남은 시간을 알려요. */
    private suspend fun showFreeToast(pkg: String) {
        val today = runtime.today(pkg)
        val leftMs = today.timeLimitMin?.let { TimeLimit.leftMs(it, today.usedMs) }
        if (leftMs != null && leftMs <= UsageMeter.WARN_MS) warnedOn[pkg] = runtime.todayKey()
        if (runtime.app(pkg)?.notifyFree == false) return
        if (leftMs == null) passToast.showOpens(pkg, runtime.label(pkg), nth = today.attempts, left = runtime.freeOpensLeftNow(pkg))
        else passToast.showTime(pkg, runtime.label(pkg), TimeLimit.usedMin(today.usedMs), TimeLimit.leftMin(leftMs))
    }

    private fun saveUsage(slice: UsageMeter.Slice) {
        if (slice.ms > 0) runtime.launch { runtime.addUsage(slice.pkg, slice.ms) }
    }

    /** 앞에 있는 앱이 바뀌었으면 그전 앱의 시간을 저장하고 새 앱을 재기 시작해요. */
    private fun syncUsage() {
        val using = tracker.using
        if (using == meter.pkg) return
        meter.switchTo(using, SystemClock.elapsedRealtime())?.let(::saveUsage)
        main.removeCallbacks(usageTick)
        if (using != null) tickUsage()
    }

    /** 쓰는 동안 조금씩 저장하면서, 정한 시간이 다 됐는지 봐요. */
    private fun tickUsage() {
        main.removeCallbacks(usageTick)
        val slice = meter.take(SystemClock.elapsedRealtime()) ?: return
        runtime.launch {
            val left = runtime.addUsage(slice.pkg, slice.ms)
            val used = runtime.today(slice.pkg).usedMs
            withContext(Dispatchers.Main) { onUsageSaved(slice.pkg, used, left) }
        }
    }

    private fun onUsageSaved(pkg: String, usedMs: Long, leftMs: Long?) {
        if (meter.pkg != pkg || instance == null) return
        // 통과했거나 급한 일로 연 동안에는 재기만 하고 멈칫하지 않아요.
        val left = leftMs?.takeIf { tracker.usingFree(pkg) }
        if (left != null && left <= 0) return onLimitReached(pkg)
        if (left != null) warnTimeLeft(pkg, usedMs, left)
        main.removeCallbacks(usageTick)
        main.postDelayed(usageTick, UsageMeter.nextCheckMs(left))
    }

    private fun onLimitReached(pkg: String) {
        if (tracker.onLimitReached(pkg) != ForegroundTracker.Action.TIME_UP) return
        syncUsage()
        app.mumchit.core.data.DiagLog.add(this, "$pkg time limit reached")
        passToast.remove()
        showTimeUp(pkg, limitMin = runtime.app(pkg)?.timeMin)
    }

    private fun warnTimeLeft(pkg: String, usedMs: Long, leftMs: Long) {
        val today = runtime.todayKey()
        if (leftMs > UsageMeter.WARN_MS || warnedOn[pkg] == today) return
        warnedOn[pkg] = today
        if (runtime.app(pkg)?.notifyFree == false) return
        passToast.showTimeSoon(pkg, runtime.label(pkg), TimeLimit.usedMin(usedMs), TimeLimit.leftMin(leftMs))
    }

    /** 통과 시간이 끝났는데 그 앱이 아직 앞에 있으면 시간 끝 화면을 띄워요. 새 시도로 세지 않아요. */
    private fun schedulePassCheck(pkg: String) {
        val until = runtime.passUntil(pkg) ?: return
        val delay = until - SystemClock.elapsedRealtime()
        if (delay <= 0) return
        main.postDelayed({
            if (tracker.onPassTimer(pkg, SystemClock.elapsedRealtime()) == ForegroundTracker.Action.TIME_UP) {
                syncUsage()
                showTimeUp(pkg)
            }
        }, delay + 500)
    }

    /**
     * 쉬는 시간이나 허락받은 시간이 끝나는 순간에 다시 판정해요. 앱 안에서 화면이 바뀌지 않으면 신호가 오지 않아서,
     * 예약해 두지 않으면 정한 시간보다 오래 열려 있어요. 설정처럼 다른 화면이 앞에 있으면 앱으로 돌아올 때 다시 봐요.
     */
    private fun scheduleBasisCheck(pkg: String) {
        main.removeCallbacksAndMessages(basisCheck)
        val left = tracker.basis?.let { runtime.basisLeftMs(pkg, it) } ?: return
        main.postAtTime({
            if (tracker.using == pkg && tracker.basis != null) judge(pkg, recheck = true)
        }, basisCheck, SystemClock.uptimeMillis() + left)
    }

    /** @param limitMin 하루에 그냥 쓸 시간을 다 써서 띄우는 것이면 그 시간(분) */
    private fun showTimeUp(pkg: String, limitMin: Int? = null) {
        val method = runtime.app(pkg)?.let { if (it.method == "MEDITATION") Method.MEDITATION else Method.TYPING } ?: Method.TYPING
        showIntervention(pkg, InterventionActivity.intent(this, pkg, attemptId = null, method = method, timeUp = true, limitMin = limitMin))
    }

    /** 멈칫 화면을 띄우고, 앱이 자기 화면으로 덮어 버렸으면 같은 시도로 다시 띄워요. */
    private fun showIntervention(pkg: String, intent: Intent) {
        tracker.onInterventionRequested(pkg)
        startActivity(intent)
        main.removeCallbacksAndMessages(showCheck)
        checkShownLater(pkg, intent)
    }

    private fun checkShownLater(pkg: String, intent: Intent) {
        main.postAtTime({
            if (tracker.shouldShowAgain(pkg)) {
                app.mumchit.core.data.DiagLog.add(this, "$pkg intervention not shown, retry")
                startActivity(intent)
                checkShownLater(pkg, intent)
            }
        }, showCheck, SystemClock.uptimeMillis() + ForegroundTracker.SHOW_CHECK_MS)
    }

    /** 멈칫 화면에서 통과하면 불러요. */
    fun onPassed(pkg: String) {
        tracker.onOpenedByUser(pkg, runtime.passUntil(pkg))
        schedulePassCheck(pkg)
        syncUsage()
    }

    /** 급한 일처럼 통과 시간 없이 열었을 때 불러요. 나갔다 오면 봐주기 시간이 적용돼요. */
    fun onOpened(pkg: String) {
        tracker.onOpenedByUser(pkg, passUntil = null)
        syncUsage()
    }

    fun onInterventionShown(pkg: String) = tracker.onInterventionShown(pkg)
    fun onInterventionHidden(pkg: String) {
        runtime.onInterventionHidden(pkg)
        tracker.onInterventionHidden(pkg, SystemClock.elapsedRealtime())
        main.postDelayed({ if (tracker.stillInFront(pkg) && usable()) onForeground(pkg) }, ForegroundTracker.LEAVING_MS)
    }

    /** 그만두고 홈으로 갈 때 멈칫 화면이 불러요. */
    fun onGoingHome(pkg: String) = tracker.onGoingHome(pkg)

    override fun onInterrupt() = Unit

    companion object {
        @Volatile var instance: MumchitAccessibilityService? = null
            private set
        private const val SETTINGS = "com.android.settings"
        private const val SKIPPED_CHECK_MS = 700L
        /** 시스템 UI와 설정은 제한 앱이 될 수 없어요. 런처는 앱 목록에서 고를 수 없게 막아요. */
        private val ignored = setOf("com.android.systemui", SETTINGS)

        fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
