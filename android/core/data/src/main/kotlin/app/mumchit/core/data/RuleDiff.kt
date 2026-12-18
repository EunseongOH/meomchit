package app.mumchit.core.data

/**
 * 규칙이 느슨해졌는지. 엄격 모드에서는 느슨하게 바꿀 때 문장을 따라 써야 해요.
 * 더 엄하게 바꾸는 건 언제든 바로 돼요.
 */
object RuleDiff {
    fun isLooser(old: RestrictedAppEntity, new: RestrictedAppEntity): Boolean {
        val oldFree = if (old.rule == RestrictedAppEntity.RULE_N_FREE) old.freeN else 0
        val newFree = if (new.rule == RestrictedAppEntity.RULE_N_FREE) new.freeN else 0
        return newFree > oldFree ||
            new.meditationSec < old.meditationSec ||
            (old.escalate && !new.escalate) ||
            new.reentrySec > old.reentrySec ||
            (old.windowMode == RestrictedAppEntity.WINDOW_ALWAYS && new.windowMode != RestrictedAppEntity.WINDOW_ALWAYS) ||
            (old.passMinutes ?: 0) < (new.passMinutes ?: 0) && old.passMinutes != null
    }
}
