package app.mumchit.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 앞에 나온 앱의 패키지 이름만 읽어요. 화면 내용은 읽지 않고, 사용자 대신 누르는 동작도 하지 않아요.
 * 개발 스펙 4.1, 4.2.
 */
class MumchitAccessibilityService : AccessibilityService() {

    private lateinit var runtime: EngineRuntime
    private val main = Handler(Looper.getMainLooper())

    private var current: String? = null
    /** 지금 앞에 있는 앱이 그냥 열렸거나 통과해서 열린 상태인지 */
    private var currentOpen = false
    private var lastPkg: String? = null
    private var lastAt = 0L

    private val passToast by lazy { PassToast(this) }

    /** 키보드 창도 앱이 바뀐 것처럼 신호가 와요. 키보드는 앞에 나온 앱으로 보지 않아요. */
    private var keyboards: Set<String> = emptySet()

    override fun onServiceConnected() {
        runtime = EngineRuntime.get(this)
        instance = this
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
        val t = SystemClock.elapsedRealtime()
        if (pkg == lastPkg && t - lastAt < 1_000) return // 1초 안 같은 앱은 한 번으로
        lastPkg = pkg
        lastAt = t
        onForeground(pkg)
    }

    private fun onForeground(pkg: String) {
        val prev = current
        if (prev != null && prev != pkg && currentOpen) runtime.markLeft(prev)
        current = pkg
        currentOpen = false
        runtime.launch {
            val decision = runtime.decideFor(pkg)
            withContext(Dispatchers.Main) { if (current == pkg) act(pkg, decision) }
        }
    }

    private suspend fun act(pkg: String, decision: Decision) {
        passToast.hideUnlessFor(pkg)
        when (decision) {
            Decision.Ignore -> Unit
            is Decision.Allow -> {
                currentOpen = true
                runtime.clearLeft(pkg)
                decision.outcome?.let { runtime.record(pkg, it) }
                if (decision.toast && runtime.app(pkg)?.notifyFree != false) {
                    passToast.show(pkg, runtime.label(pkg), nth = runtime.today(pkg).attempts, left = runtime.freeOpensLeftNow(pkg))
                }
                schedulePassCheck(pkg)
            }
            is Decision.Intervene -> {
                passToast.remove() // 멈칫 화면을 가리지 않게요
                val id = runtime.record(pkg, Outcome.PENDING, decision.method)
                startActivity(InterventionActivity.intent(this, pkg, id, decision.method, timeUp = false))
            }
        }
    }

    /** 통과 시간이 끝났는데 그 앱이 아직 앞에 있으면 시간 끝 화면을 띄워요. 새 시도로 세지 않아요. */
    private fun schedulePassCheck(pkg: String) {
        val until = runtime.passUntil(pkg) ?: return
        val delay = until - SystemClock.elapsedRealtime()
        if (delay <= 0) return
        main.postDelayed({
            if (current == pkg && (runtime.passUntil(pkg) ?: 0) <= SystemClock.elapsedRealtime()) {
                currentOpen = false
                val method = runtime.app(pkg)?.let { if (it.method == "MEDITATION") Method.MEDITATION else Method.TYPING }
                    ?: Method.TYPING
                startActivity(InterventionActivity.intent(this, pkg, attemptId = null, method = method, timeUp = true))
            }
        }, delay + 500)
    }

    /** 멈칫 화면에서 통과하면 불러요. */
    fun onPassed(pkg: String) {
        if (current == pkg || current == null) {
            current = pkg
            currentOpen = true
        }
        schedulePassCheck(pkg)
    }

    /** 급한 일처럼 통과 시간 없이 열었을 때 불러요. 나갔다 오면 봐주기 시간이 적용돼요. */
    fun onOpened(pkg: String) {
        current = pkg
        currentOpen = true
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
