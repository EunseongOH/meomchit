package app.mumchit.engine

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

object AccessibilityStatus {
    /** 멈칫 접근성 서비스가 켜져 있는지. 권한 화면에서 돌아올 때마다 다시 확인해요. */
    fun isEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, MumchitAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}

/** 접근성 설정을 여는 방법. 목록 맨 위가 아니라 멈칫 항목으로 바로 가요. */
object AccessibilitySettings {
    private const val FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
    private const val SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"

    /** 먼저 시도할 순서대로. 기기가 지원하지 않는 화면은 건너뛰어요. */
    fun intents(context: Context): List<android.content.Intent> {
        val component = ComponentName(context, MumchitAccessibilityService::class.java).flattenToString()
        val details = android.content.Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(android.content.Intent.EXTRA_COMPONENT_NAME, component)
        // 상세 화면을 못 여는 기기는 목록을 열고 멈칫 항목을 강조해요(삼성 등 많은 기기가 지원해요).
        val highlighted = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(FRAGMENT_ARG_KEY, component)
            .putExtra(SHOW_FRAGMENT_ARGS, android.os.Bundle().apply { putString(FRAGMENT_ARG_KEY, component) })
        return listOf(details, highlighted).map { it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    /** 사용자가 공개 안내에 동의한 뒤에만 불러요(Play 접근성 정책). */
    fun open(context: Context) {
        for (intent in intents(context)) {
            try {
                context.startActivity(intent)
                return
            } catch (_: android.content.ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }
}
