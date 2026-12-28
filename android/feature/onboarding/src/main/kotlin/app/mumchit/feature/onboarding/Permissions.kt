package app.mumchit.feature.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.Track
import app.mumchit.engine.AccessibilityStatus

/**
 * 온보딩 권한 상태. 기능 명세 3.2와 개발 스펙 4.2를 따라요.
 * 접근성 모드에서는 멈칫 화면을 액티비티로 띄워서 "다른 앱 위에 표시"를 요청하지 않아요.
 */
data class PermissionStatus(
    val accessibility: Boolean,
    val usage: Boolean,
    val notifications: Boolean,
    val battery: Boolean,
) {
    /** 필수 권한 중 남은 수 */
    val requiredLeft: Int get() = if (accessibility) 0 else 1

    companion object {
        fun read(context: Context) = PermissionStatus(
            accessibility = AccessibilityStatus.isEnabled(context),
            usage = InstalledApps.hasUsageAccess(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        ).also { Track.permissions("accessibility" to it.accessibility, "usage" to it.usage, "notifications" to it.notifications, "battery" to it.battery) }
    }
}

object SettingsIntents {
    private fun Intent.task() = addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun usage(context: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}")).task()
    fun usageFallback() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).task()
    fun notifications(context: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).task()
    /**
     * 앱 정보 화면으로 보내요. 삼성은 여기의 배터리 항목에서 "제한 없음"을 고르면 돼요.
     * 앱이 직접 예외를 요청하는 방식은 Play 정책상 쓰지 않아요.
     */
    fun battery(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).task()
    fun batteryFallback() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).task()
}
