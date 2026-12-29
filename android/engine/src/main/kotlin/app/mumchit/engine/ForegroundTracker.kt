package app.mumchit.engine

/**
 * 지금 앞에 있는 앱과 그 앱이 열린 상태인지를 기억해요.
 * 접근성 신호는 같은 앱 안에서 화면이나 대화상자가 바뀔 때도 와요. 이미 열어 준 앱을 계속 쓰는 중이면 새로 연 것으로 세지 않아요.
 * 메인 스레드에서만 불러요. 시각은 elapsedRealtime이에요.
 */
class ForegroundTracker(private val onLeft: (String) -> Unit) {

    enum class Action {
        /** 할 일이 없어요. */
        IGNORE,
        /** 새로 연 것이라 판정해요. */
        JUDGE,
        /** 잠시 쉬기처럼 끝이 있는 이유로 열려 있어요. 그 이유가 아직 맞는지만 다시 봐요. */
        RECHECK,
        /** 통과 시간이 끝났는데 아직 쓰고 있어요. */
        TIME_UP,
    }

    var current: String? = null
        private set
    /** 앞에 있는 앱이 그냥 열렸거나 통과해서 열린 상태인지 */
    var isOpen = false
        private set

    /**
     * 어떻게 열렸는지.
     * @property until 통과해서 열었을 때 끝나는 시각. 통과 시간 없이 열었으면 null
     * @property free 그냥 열기로 열었는지. 정한 시간이 있으면 쓰던 중에도 끝나요
     * @property basis 끝날 수 있는 이유(잠시 쉬기, 허락, 시간대 밖)로 열었으면 그 이유
     */
    private data class Opened(val until: Long? = null, val basis: Outcome? = null, val free: Boolean = false)

    private var opened = Opened()
    /** 지금 앞에 있는 앱이 끝이 있는 이유로 열려 있으면 그 이유 */
    val basis: Outcome? get() = opened.basis.takeIf { isOpen }
    /** 휴대폰 설정이나 멈칫 앱처럼 판정하지 않는 화면이 앞에 와 있는지. 열린 상태는 그대로 두고 시간만 재지 않아요. */
    private var away = false

    /** 지금 시간을 재야 할 앱. 열어 준 앱이 맨 앞에 있을 때만 있어요. */
    val using: String? get() = current?.takeIf { isOpen && !away }
    /** 나갔다가 봐주기 시간 안에 돌아오면 열린 이유를 이어 가요. 다시 연다고 시간이 늘지 않아요. */
    private val lastOpened = HashMap<String, Opened>()
    /** 멈칫 화면이 맨 앞에서 가리고 있는 앱 */
    private var covered: String? = null
    /** 멈칫 화면을 띄우라고 했는데 아직 앞에 나오지 않은 앱 */
    private var awaiting: String? = null
    private var retries = 0
    /** 그만두고 홈으로 가는 중인 앱. 멈칫 화면이 사라진 때부터 leavingUntil까지는 뒤에 남은 앱의 신호로 봐요. */
    private var goingHome: String? = null
    private var leaving: String? = null
    private var leavingUntil = 0L
    private var signaledWhileLeaving = false
    private var lastPkg: String? = null
    private var lastAt = 0L

    fun onEvent(pkg: String, now: Long): Action {
        away = false
        if (pkg == current && isOpen) {
            val until = opened.until
            return when {
                until != null && now >= until -> expire()
                opened.basis != null -> Action.RECHECK
                else -> Action.IGNORE
            }
        }
        // 멈칫 화면 뒤에서 그 앱이 화면을 바꿔도 다시 판정하지 않아요.
        if (pkg == covered) return Action.IGNORE
        // 멈칫 화면이 아직 안 나왔으면 shouldShowAgain이 다시 띄워요. 새 시도로 세지 않아요.
        if (pkg == awaiting) return Action.IGNORE
        // 방금 그만두고 홈으로 가는 앱이 뒤에서 신호를 보내도 새로 연 것이 아니에요.
        if (pkg == leaving && now < leavingUntil) {
            signaledWhileLeaving = true
            return Action.IGNORE
        }
        if (pkg == lastPkg && now - lastAt < SAME_EVENT_MS) return Action.IGNORE
        val prev = current
        if (prev != null && prev != pkg && isOpen) onLeft(prev)
        lastPkg = pkg
        lastAt = now
        current = pkg
        awaiting = null
        close()
        return Action.JUDGE
    }

    /** 판정 결과로 그냥 열었어요. reason이 null이면 봐주기나 통과 시간 안이에요. */
    fun onAllowed(pkg: String, reason: Outcome?, passUntil: Long?) {
        if (current != pkg) return
        open(pkg, when {
            passUntil != null -> Opened(until = passUntil)
            reason == null -> lastOpened[pkg] ?: Opened()
            else -> Opened(basis = reason.takeIf { it in ENDING }, free = reason == Outcome.FREE_OPEN)
        })
    }

    /** 멈칫 화면에서 통과하거나 급한 일로 열었어요. 급한 일은 passUntil이 없어요. */
    fun onOpenedByUser(pkg: String, passUntil: Long?) {
        current = pkg
        open(pkg, Opened(until = passUntil))
    }

    private fun open(pkg: String, how: Opened) {
        isOpen = true
        away = false
        awaiting = null
        opened = how
        lastOpened[pkg] = how
    }

    /** 열린 이유가 끝나서 다시 멈칫해요. */
    fun close() {
        isOpen = false
        opened = Opened()
    }

    /** 화면을 끄면 앱에서 나간 것으로 봐요. 봐주기 시간 안에 다시 켜면 이어서 써요. */
    fun onScreenOff() {
        val pkg = current ?: return
        if (isOpen) onLeft(pkg)
        close()
        awaiting = null
        lastPkg = null
    }

    /** RECHECK 결과가 아직 같은 이유인지 */
    fun stillAllowed(pkg: String, decision: Decision): Boolean =
        current == pkg && isOpen && decision is Decision.Allow && (decision.outcome == null || decision.outcome == opened.basis)

    /** 예약해 둔 시각이 됐을 때 불러요. 아직 쓰고 있으면 TIME_UP */
    fun onPassTimer(pkg: String, now: Long): Action {
        val until = opened.until
        return if (pkg == current && isOpen && until != null && now >= until) expire() else Action.IGNORE
    }

    /** 앞에 있는 앱을 그냥 열기로 쓰고 있는지. 통과했거나 급한 일로 열었으면 아니에요. */
    fun usingFree(pkg: String): Boolean = using == pkg && opened.free

    /** 정한 시간을 다 썼어요. 그냥 열기로 쓰던 중이면 TIME_UP */
    fun onLimitReached(pkg: String): Action = if (usingFree(pkg)) expire() else Action.IGNORE

    /** 판정하지 않는 화면(휴대폰 설정, 멈칫 앱)이 앞에 나왔어요. */
    fun onAway() { away = true }

    private fun expire(): Action {
        close()
        return Action.TIME_UP
    }

    /** 멈칫 화면을 띄우라고 했어요. 앞에 나올 때까지 SHOW_CHECK_MS마다 shouldShowAgain을 물어봐요. */
    fun onInterventionRequested(pkg: String) {
        if (current != pkg) return
        awaiting = pkg
        retries = 0
    }

    /**
     * 멈칫 화면이 아직 안 나와서 다시 띄워야 하는지.
     * 켜지면서 자기 화면을 연달아 띄우는 앱은 멈칫 화면이 나오기 전에 그 위를 덮어요.
     */
    fun shouldShowAgain(pkg: String): Boolean {
        if (awaiting != pkg) return false
        if (retries >= MAX_SHOW_RETRIES) {
            awaiting = null
            lastPkg = null // 다음 신호에서 다시 판정해요
            return false
        }
        retries++
        return true
    }

    fun onInterventionShown(pkg: String) {
        covered = pkg
        if (awaiting == pkg) awaiting = null
    }

    /** 멈칫 화면이 앞에서 물러났어요. 고르지 않은 채로 앱이 다시 보이면 바로 판정해요. */
    fun onInterventionHidden(pkg: String, now: Long) {
        if (covered == pkg) covered = null
        if (lastPkg == pkg) lastPkg = null
        if (goingHome == pkg) {
            leaving = pkg
            leavingUntil = now + LEAVING_MS
            signaledWhileLeaving = false
        }
        goingHome = null
    }

    /** 그만두고 홈으로 가요. 곧 onInterventionHidden이 와요. */
    fun onGoingHome(pkg: String) { goingHome = pkg }

    /** 홈으로 갈 시간이 지났는데 다른 앱이 나오지 않았고 그 앱이 신호를 보냈으면, 아직 앞에 있는 거라 판정해야 해요. */
    fun stillInFront(pkg: String): Boolean {
        val still = leaving == pkg && signaledWhileLeaving && current == pkg
        if (leaving == pkg) leaving = null
        return still
    }

    companion object {
        /** 앱을 열 때 신호가 여러 번 와요. 이 안의 같은 앱은 한 번으로 봐요. */
        const val SAME_EVENT_MS = 1_000L
        /** 그만둔 뒤 홈 화면이 나올 때까지 기다리는 시간. 사람이 홈에서 다시 여는 것보다 짧게 둬요. */
        const val LEAVING_MS = 1_000L
        /** 멈칫 화면이 나왔는지 확인하는 간격과 다시 띄우는 횟수 */
        const val SHOW_CHECK_MS = 700L
        const val MAX_SHOW_RETRIES = 5
        private val ENDING = setOf(Outcome.PAUSED_OPEN, Outcome.UNLOCKED_OPEN, Outcome.OUTSIDE_WINDOW)
    }
}
