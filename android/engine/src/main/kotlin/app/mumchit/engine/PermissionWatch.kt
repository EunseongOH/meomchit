package app.mumchit.engine

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * 권한을 켜러 시스템 설정에 간 사이, 켜지는 순간 멈칫을 다시 앞으로 불러와요.
 * 이용자가 뒤로 가기를 몇 번 눌러야 하는지 몰라 헤매지 않게 하려는 거예요.
 *
 * - 접근성: 서비스가 연결되는 순간(onServiceConnected) 불러와요.
 * - 사용 기록, 배터리: 0.5초마다 확인하다가 켜지면 불러와요. 3분이 지나면 그만 봐요.
 * 앱이 뒤에 있을 때 화면을 띄울 수 있는 건 접근성 서비스라서, 서비스가 있으면 서비스로 띄워요.
 */
object PermissionWatch {
    private const val LIMIT_MS = 3 * 60_000L
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var awaitingAccessibilityUntil = 0L
    private var poll: Runnable? = null

    /** 접근성 설정으로 보내기 직전에 불러요. */
    fun expectAccessibility() {
        awaitingAccessibilityUntil = SystemClock.elapsedRealtime() + LIMIT_MS
    }

    /** 서비스가 연결됐을 때 서비스가 불러요. 기다리던 중이었으면 멈칫을 앞으로 불러와요. */
    internal fun onAccessibilityConnected(service: Context) {
        if (SystemClock.elapsedRealtime() < awaitingAccessibilityUntil) {
            awaitingAccessibilityUntil = 0L
            bringBack(service)
        }
    }

    /** 사용 기록이나 배터리 설정으로 보내기 직전에 불러요. granted가 참이 되면 멈칫을 불러와요. */
    fun expect(context: Context, granted: () -> Boolean) {
        val app = context.applicationContext
        stop()
        val until = SystemClock.elapsedRealtime() + LIMIT_MS
        val r = object : Runnable {
            override fun run() {
                if (SystemClock.elapsedRealtime() > until) { poll = null; return }
                if (runCatching(granted).getOrDefault(false)) { poll = null; bringBack(MumchitAccessibilityService.instance ?: app); return }
                main.postDelayed(this, 500)
            }
        }
        poll = r
        main.postDelayed(r, 800)
    }

    /** 멈칫으로 돌아왔으면 더 볼 필요가 없어요. */
    fun stop() {
        poll?.let(main::removeCallbacks)
        poll = null
    }

    private fun bringBack(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        // 이미 있는 멈칫 화면을 그대로 앞으로 가져와요(새로 만들지 않아요).
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { context.startActivity(launch) }
    }
}
