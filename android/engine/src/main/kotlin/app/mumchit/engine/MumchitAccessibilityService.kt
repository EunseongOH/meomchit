package app.mumchit.engine

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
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

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = tracker.onScreenOff()
    }

    /** 멈칫 화면이 나왔는지 보는 예약을 한꺼번에 지울 때 쓰는 표시 */
    private val showCheck = Any()

    private val passToast by lazy { PassToast(this) }

    /** 키보드 창도 앱이 바뀐 것처럼 신호가 와요. 키보드는 앞에 나온 앱으로 보지 않아요. */
    private var keyboards: Set<String> = emptySet()

    override fun onServiceConnected() {
        runtime = EngineRuntime.get(this)
        instance = this
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        keyboards = runCatching {
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        app.mumchit.core.data.DiagLog.add(this, "service connected")
        PermissionWatch.onAccessibilityConnected(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        app.mumchit.core.data.DiagLog.add(this, "service unbind")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        main.removeCallbacksAndMessages(showCheck)
        runCatching { unregisterReceiver(screenOff) } // 연결되기 전에 끝나면 등록한 적이 없어요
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
        if (pkg == packageName || pkg in ignored || pkg in keyboards) return
        when (tracker.onEvent(pkg, SystemClock.elapsedRealtime())) {
            ForegroundTracker.Action.IGNORE -> Unit
            ForegroundTracker.Action.JUDGE -> judge(pkg)
            ForegroundTracker.Action.RECHECK -> judge(pkg, recheck = true)
            ForegroundTracker.Action.TIME_UP -> showTimeUp(pkg)
        }
    }

    private fun judge(pkg: String, recheck: Boolean = false) {
        runtime.launch {
            val decision = runtime.decideFor(pkg)
            withContext(Dispatchers.Main) {
                if (tracker.current != pkg) return@withContext
                if (recheck) {
                    // 다시 보는 사이에 이미 멈칫했거나, 열린 이유가 그대로면 그냥 둬요.
                    if (!tracker.isOpen || tracker.stillAllowed(pkg, decision)) return@withContext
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
                if (decision.toast && runtime.app(pkg)?.notifyFree != false) {
                    passToast.show(pkg, runtime.label(pkg), nth = runtime.today(pkg).attempts, left = runtime.freeOpensLeftNow(pkg))
                }
                schedulePassCheck(pkg)
            }
            is Decision.Intervene -> {
                passToast.remove() // 멈칫 화면을 가리지 않게요
                val attempt = runtime.beginIntervention(pkg, decision.method)
                showIntervention(pkg, InterventionActivity.intent(this, pkg, attempt.id, attempt.method, timeUp = false))
            }
        }
    }

    /** 통과 시간이 끝났는데 그 앱이 아직 앞에 있으면 시간 끝 화면을 띄워요. 새 시도로 세지 않아요. */
    private fun schedulePassCheck(pkg: String) {
        val until = runtime.passUntil(pkg) ?: return
        val delay = until - SystemClock.elapsedRealtime()
        if (delay <= 0) return
        main.postDelayed({
            if (tracker.onPassTimer(pkg, SystemClock.elapsedRealtime()) == ForegroundTracker.Action.TIME_UP) showTimeUp(pkg)
        }, delay + 500)
    }

    private fun showTimeUp(pkg: String) {
        val method = runtime.app(pkg)?.let { if (it.method == "MEDITATION") Method.MEDITATION else Method.TYPING } ?: Method.TYPING
        showIntervention(pkg, InterventionActivity.intent(this, pkg, attemptId = null, method = method, timeUp = true))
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
    }

    /** 급한 일처럼 통과 시간 없이 열었을 때 불러요. 나갔다 오면 봐주기 시간이 적용돼요. */
    fun onOpened(pkg: String) = tracker.onOpenedByUser(pkg, passUntil = null)

    fun onInterventionShown(pkg: String) = tracker.onInterventionShown(pkg)
    fun onInterventionHidden(pkg: String) {
        runtime.onInterventionHidden(pkg)
        tracker.onInterventionHidden(pkg)
    }

    override fun onInterrupt() = Unit

    companion object {
        @Volatile var instance: MumchitAccessibilityService? = null
            private set
        /** 시스템 UI와 설정은 제한 앱이 될 수 없어요. 런처는 앱 목록에서 고를 수 없게 막아요. */
        private val ignored = setOf("com.android.systemui", "com.android.settings")

        fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
