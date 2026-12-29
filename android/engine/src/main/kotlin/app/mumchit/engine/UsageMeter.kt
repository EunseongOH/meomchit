package app.mumchit.engine

import app.mumchit.core.data.TimeLimit

/**
 * 제한한 앱이 앞에 있는 시간을 재요. 재고 있는 앱은 하나뿐이고, 조금씩 끊어서 꺼내 가요.
 * 메인 스레드에서만 불러요. 시각은 elapsedRealtime이에요.
 */
class UsageMeter {
    data class Slice(val pkg: String, val ms: Long)

    var pkg: String? = null
        private set
    private var since = 0L

    /** 지금까지 잰 시간을 꺼내고, 이어서 다시 재요. */
    fun take(now: Long): Slice? {
        val p = pkg ?: return null
        val ms = (now - since).coerceAtLeast(0)
        since = now
        return Slice(p, ms)
    }

    /** 앞에 있는 앱이 바뀌었어요. null이면 재지 않아요. 그전 앱을 쓴 시간을 돌려줘요. */
    fun switchTo(next: String?, now: Long): Slice? {
        val before = take(now)
        pkg = next
        since = now
        return before
    }

    companion object {
        /** 쓰는 동안 이 간격으로 저장해요. 멈칫이 갑자기 꺼져도 이만큼만 잃어요. */
        const val SAVE_MS = 30_000L
        /** 이만큼 남으면 미리 알려요. */
        const val WARN_MS = 5 * TimeLimit.MINUTE_MS

        /** 다음에 다시 볼 때까지 기다릴 시간. 미리 알릴 때와 다 쓸 때를 놓치지 않아요. */
        fun nextCheckMs(leftMs: Long?): Long = when {
            leftMs == null -> SAVE_MS
            leftMs > WARN_MS -> minOf(SAVE_MS, leftMs - WARN_MS)
            else -> minOf(SAVE_MS, leftMs)
        }.coerceAtLeast(MIN_CHECK_MS)

        private const val MIN_CHECK_MS = 200L
    }
}
