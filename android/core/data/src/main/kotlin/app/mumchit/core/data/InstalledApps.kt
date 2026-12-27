package app.mumchit.core.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process

data class InstalledApp(val pkg: String, val label: String, val dailyAvgMinutes: Int?)

/** 앱 선택 목록. 사용 정보 권한이 있으면 지난 7일 평균 사용 시간 순, 없으면 이름 순이에요. */
object InstalledApps {
    /** 제한 앱으로 고를 수 없는 앱. 기능 명세 4.3 */
    private val excluded = setOf("com.android.settings", "com.android.phone", "com.android.dialer", "com.google.android.dialer",
        "com.samsung.android.dialer", "com.android.systemui")

    fun list(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.queryIntentActivities(launcher, 0)
        }
        val usage = if (hasUsageAccess(context)) weeklyMinutes(context) else emptyMap()
        return resolved.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { (pkg, _) -> pkg != context.packageName && pkg !in excluded }
            .map { (pkg, label) -> InstalledApp(pkg, label, usage[pkg]?.let { it / 7 }) }
            .sortedWith(compareByDescending<InstalledApp> { it.dailyAvgMinutes ?: -1 }.thenBy { it.label })
    }

    /** 한 앱의 지난 7일 하루 평균 사용 시간(분). 권한이 없거나 쓴 적이 없으면 null */
    fun dailyAvgMinutes(context: Context, pkg: String): Int? =
        if (hasUsageAccess(context)) weeklyMinutes(context)[pkg]?.let { it / 7 }?.takeIf { it > 0 } else null

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun weeklyMinutes(context: Context): Map<String, Int> {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - 7L * 24 * 60 * 60 * 1000
        return usm.queryAndAggregateUsageStats(start, end).mapValues { (it.value.totalTimeInForeground / 60_000).toInt() }
    }
}
