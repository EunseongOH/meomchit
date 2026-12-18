package app.mumchit.engine

/**
 * 많이 열수록 조금씩 길게. 같은 날 같은 앱에서 멈칫 화면을 본 횟수로 정해요.
 * 단계 숫자는 개발 스펙 13장의 미정 항목이라 여기 한 곳에만 둬요.
 */
object Escalation {
    /** 이 횟수부터 한 단계씩 길어져요 */
    private const val EVERY = 3
    private const val MAX_STEP = 2

    fun step(seenToday: Int, on: Boolean): Int = if (!on) 0 else ((seenToday - 1) / EVERY).coerceIn(0, MAX_STEP)

    /** 명상 길이: 단계마다 기본 길이의 절반씩 늘어요 */
    fun meditationSec(base: Int, step: Int) = base + base / 2 * step

    /** 문장 수: 단계마다 한 문장씩 더 이어 써요 */
    fun sentenceCount(step: Int) = 1 + step
}

/** 멈칫 화면 문장 고르기. 순수 함수라 테스트해요. */
object SentencePick {
    fun candidates(pkg: String, sourceMine: Boolean, sourceDefault: Boolean, mine: List<app.mumchit.core.data.SentenceEntity>, defaults: List<String>): List<String> {
        val own = if (sourceMine) mine.filter { it.enabled && it.appliesTo(pkg) }.map { it.text } else emptyList()
        val all = own + if (sourceDefault) defaults else emptyList()
        return all.ifEmpty { defaults }
    }

    fun pick(candidates: List<String>, count: Int, random: kotlin.random.Random = kotlin.random.Random): String =
        candidates.shuffled(random).take(count.coerceAtMost(candidates.size)).joinToString(" ")
}
