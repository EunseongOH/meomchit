package app.mumchit.engine

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.CrashLog
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import kotlin.math.min
import kotlin.math.roundToInt
import app.mumchit.core.design.R as DesignR

/**
 * 그냥 열림 알림(캔버스의 PassToast). 제한한 앱 위쪽에 쉼이와 남은 횟수를 2초 동안 보여줘요.
 * 시스템 토스트는 위치와 모양을 바꿀 수 없어서 접근성 오버레이 창으로 띄워요(개발 스펙 4.2). 다른 권한은 필요 없어요.
 * 손가락은 그대로 아래 앱에 닿아요. 메인 스레드에서만 불러요.
 */
internal class PassToast(private val service: AccessibilityService) {

    private val main = Handler(Looper.getMainLooper())
    private val windows = service.getSystemService(WindowManager::class.java)
    private val accessibility = service.getSystemService(AccessibilityManager::class.java)
    private var window: View? = null
    private var shownFor: String? = null

    /** @param nth 오늘 이 앱을 연 순서, @param left 이번에 열고 나서 남은 그냥 열기 횟수 */
    fun showOpens(pkg: String, label: String, nth: Int, left: Int) = show(pkg, service.getString(R.string.pass_toast_title, label, nth),
        if (left > 0) service.getString(R.string.pass_toast_left, left) else service.getString(R.string.pass_toast_last))

    /** 시간 규칙인 앱을 열었을 때. 오늘 처음이면 쓴 시간 없이 앱 이름만 보여줘요. */
    fun showTime(pkg: String, label: String, usedMin: Int, leftMin: Int) =
        show(pkg, timeTitle(label, usedMin), service.getString(R.string.pass_toast_time_left, service.durationText(leftMin)))

    /** 쓰던 중 정한 시간이 얼마 안 남았을 때 */
    fun showTimeSoon(pkg: String, label: String, usedMin: Int, leftMin: Int) =
        show(pkg, timeTitle(label, usedMin), service.getString(R.string.pass_toast_time_soon, service.durationText(leftMin)))

    private fun timeTitle(label: String, usedMin: Int) =
        if (usedMin == 0) label else service.getString(R.string.pass_toast_time_title, label, service.durationText(usedMin))

    private fun show(pkg: String, title: String, body: String) {
        remove()
        // 안내를 못 띄워도 판정과 통과 시간은 그대로 이어져야 해요.
        try {
            val card = card(title, body)
            val root = FrameLayout(service).apply {
                // 그림자가 잘리지 않게 창을 카드보다 넉넉하게 잡아요.
                setPadding(dp(12), dp(12), dp(12), dp(28))
                clipToPadding = false
                addView(card, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
            windows.addView(root, params())
            window = root
            shownFor = pkg
            card.alpha = 0f
            card.translationY = -dp(16).toFloat()
            card.animate().alpha(1f).translationY(0f).setDuration(FADE_MS).start()
            main.postDelayed({ fadeOut(root, card) }, showMs())
            announce(title, body)
        } catch (e: Exception) {
            CrashLog.write(service, "pass toast", e)
            remove()
        }
    }

    /** 다른 앱으로 옮겨 갔으면 바로 치워요. */
    fun hideUnlessFor(pkg: String) {
        if (shownFor != pkg) remove()
    }

    fun remove() {
        main.removeCallbacksAndMessages(null)
        // 서비스가 꺼지면서 시스템이 먼저 치웠을 수 있어요.
        window?.let { v -> runCatching { windows.removeViewImmediate(v) } }
        window = null
        shownFor = null
    }

    private fun fadeOut(root: View, card: View) {
        card.animate().alpha(0f).translationY(-dp(16).toFloat()).setDuration(FADE_MS)
            .withEndAction { if (window === root) remove() }.start()
    }

    /** 누를 수 없는 창은 화면 읽어주기가 찾지 못해요. 시스템 토스트처럼 뜰 때 한 번 읽어 달라고 알려요. */
    private fun announce(title: String, body: String) {
        if (!accessibility.isEnabled) return
        @Suppress("DEPRECATION") // 새 생성자는 API 30부터예요
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED)
        event.packageName = service.packageName
        event.className = PassToast::class.java.name
        event.text.add(title)
        event.text.add(body)
        accessibility.sendAccessibilityEvent(event)
    }

    private fun card(title: String, body: String) = LinearLayout(service).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(8), dp(14), dp(8))
        background = GradientDrawable().apply {
            setColor(MumchitColors.NeutralCta.toArgb())
            cornerRadius = dp(14).toFloat()
        }
        elevation = dp(6).toFloat()
        addView(ImageView(service).apply { setImageResource(Mood.CALM.res) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(
            LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 14f, DesignR.font.pretendard_bold, Color.WHITE).apply {
                    // 앱 이름이 길어도 뒤의 "오늘 N번째"는 남겨요.
                    setSingleLine()
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                })
                addView(text(body, 13f, DesignR.font.pretendard_regular, MumchitColors.Disabled.toArgb()))
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(8) },
        )
    }

    private fun text(value: String, sizeSp: Float, @FontRes font: Int, color: Int) = TextView(service).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        // Pretendard에는 한자가 없어서 일본어는 휴대폰 글꼴로 보여줘요.
        typeface = if (AppLanguage.of(service) == AppLanguage.JAPANESE) Typeface.DEFAULT_BOLD else ResourcesCompat.getFont(service, font)
        setTextColor(color)
    }

    private fun params() = WindowManager.LayoutParams(
        // 가로 화면과 태블릿에서는 너무 넓어지지 않게 해요.
        min(service.resources.displayMetrics.widthPixels, dp(MAX_WIDTH_DP)),
        WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        this.title = WINDOW_TITLE
    }

    /** 기본 2초. 접근성 설정에서 안내를 더 오래 보기로 했으면 그 시간을 따라요. */
    private fun showMs(): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return SHOW_MS.toLong()
        return accessibility
            .getRecommendedTimeoutMillis(SHOW_MS, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_ICONS)
            .toLong()
    }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).roundToInt()

    companion object {
        /** 창 목록(dumpsys window)에 보이는 이름. E2E가 이 이름으로 찾아요. */
        const val WINDOW_TITLE = "MumchitPassToast"
        private const val SHOW_MS = 2_000
        private const val FADE_MS = 200L
        private const val MAX_WIDTH_DP = 440
    }
}
