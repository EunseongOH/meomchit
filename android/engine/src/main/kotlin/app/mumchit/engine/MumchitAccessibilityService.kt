package app.mumchit.engine

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 앞에 나온 앱의 패키지 이름만 읽어요. 화면 내용은 읽지 않고, 사용자 대신 누르는 동작도 하지 않아요.
 * 개발 스펙 4.1, 4.2. 판정과 화면 띄우기는 2단계에서 이어서 만들어요.
 */
class MumchitAccessibilityService : AccessibilityService() {

    private var lastPkg: String? = null
    private var lastAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (pkg == lastPkg && now - lastAt < 1_000) return // 1초 안 같은 앱은 한 번으로
        lastPkg = pkg
        lastAt = now
        // TODO(2단계): EngineState를 Room에서 받아 decide() 결과에 따라 InterventionActivity를 띄워요.
    }

    override fun onInterrupt() = Unit
}
