package app.mumchit.engine

/**
 * 고르지 않은 멈칫 화면이 곧바로 다시 뜰 때 같은 시도로 이어 줘요. 한 번 열려고 한 것이 여러 번으로 세지지 않아요.
 * 시각은 elapsedRealtime이에요.
 */
class RepeatGuard {
    data class Attempt(val id: String, val pkg: String, val method: Method)

    private var last: Attempt? = null
    private var lastAt = 0L

    fun onRecorded(attempt: Attempt, now: Long) {
        last = attempt
        lastAt = now
    }

    /** 이어 갈 시도. 없으면 새 시도예요. 이어 갈 때마다 [WINDOW_MS]를 처음부터 다시 재요. */
    fun resume(pkg: String, now: Long): Attempt? {
        val a = last?.takeIf { it.pkg == pkg && now - lastAt <= WINDOW_MS } ?: return null
        lastAt = now
        return a
    }

    /** 고르지 않고 나갔으면 그때부터 다시 재고, 골랐으면 끝난 시도라 더 이어 가지 않아요. */
    fun onFinished(id: String, outcome: Outcome, now: Long) {
        if (last?.id != id) return
        if (outcome == Outcome.LEFT) lastAt = now else last = null
    }

    fun clear() { last = null }

    companion object {
        /** 이 안에 같은 앱이 다시 나타나면 같은 시도로 봐요. */
        const val WINDOW_MS = 5_000L
    }
}
