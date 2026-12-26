package app.mumchit.engine

/**
 * 고르지 않은 멈칫 화면이 곧바로 다시 뜰 때 같은 시도로 이어 줘요. 한 번 열려고 한 것이 여러 번으로 세지지 않아요.
 * 멈칫 화면(메인 스레드)과 판정(백그라운드)이 함께 불러요. 시각은 elapsedRealtime이에요.
 */
class RepeatGuard {
    data class Attempt(val id: String, val pkg: String, val method: Method)

    private var last: Attempt? = null
    private var lastAt = 0L

    @Synchronized fun onRecorded(attempt: Attempt, now: Long) {
        last = attempt
        lastAt = now
    }

    /** 이어 갈 시도. 없으면 새 시도예요. 이어 갈 때마다 [WINDOW_MS]를 처음부터 다시 재요. */
    @Synchronized fun resume(pkg: String, now: Long): Attempt? {
        val a = last?.takeIf { it.pkg == pkg && now - lastAt <= WINDOW_MS } ?: return null
        lastAt = now
        return a
    }

    /** 멈칫 화면이 가려졌어요. 오래 떠 있던 화면도 가려진 때부터 재요. */
    @Synchronized fun onHidden(pkg: String, now: Long) {
        if (last?.pkg == pkg) lastAt = now
    }

    /** 고르지 않고 나갔으면 그때부터 다시 재고, 골랐으면 끝난 시도라 더 이어 가지 않아요. */
    @Synchronized fun onFinished(id: String, outcome: Outcome, now: Long) {
        if (last?.id != id) return
        if (outcome == Outcome.LEFT) lastAt = now else last = null
    }

    @Synchronized fun clear() { last = null }

    companion object {
        /** 이 안에 같은 앱이 다시 나타나면 같은 시도로 봐요. */
        const val WINDOW_MS = 5_000L
    }
}
