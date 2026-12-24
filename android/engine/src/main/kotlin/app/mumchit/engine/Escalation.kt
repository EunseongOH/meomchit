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
    /** 여러 문장을 이어 써도 이 길이를 넘기지 않아요. 멈칫 화면의 7줄 안에 다 보여야 해요(기능 명세 4.3). */
    const val MAX_LENGTH = 100

    /** 출처별 문장 묶음. 비어 있는 출처는 빼고, 모두 비면 기본 문장 모음을 써요. */
    fun pools(
        pkg: String, sourceMine: Boolean, sourceDefault: Boolean, mine: List<app.mumchit.core.data.SentenceEntity>, defaults: List<String>,
        sourceEnglish: Boolean = false, english: List<String> = emptyList(),
    ): List<List<String>> {
        val own = if (sourceMine) mine.filter { it.enabled && it.appliesTo(pkg) }.map { it.text } else emptyList()
        return listOf(own, if (sourceDefault) defaults else emptyList(), if (sourceEnglish) english else emptyList()).filter { it.isNotEmpty() }.ifEmpty { listOf(defaults) }
    }

    /** 최근에 나온 문장은 빼요. 남은 문장이 모자라면 빼지 않아요. */
    fun fresh(pools: List<List<String>>, recent: Collection<String>, count: Int): List<List<String>> {
        val left = pools.map { p -> p.filter { it !in recent } }.filter { it.isNotEmpty() }
        return if (left.sumOf { it.size } >= count) left else pools
    }

    /**
     * 출처를 먼저 고르고 그 안에서 문장을 골라요. 기본 문장이 많아도 내 문장이 묻히지 않아요.
     * 첫 문장은 길어도 쓰고, 다음 문장부터는 [MAX_LENGTH] 안에 들어갈 때만 이어 붙여요.
     */
    fun pick(pools: List<List<String>>, count: Int, random: kotlin.random.Random = kotlin.random.Random): List<String> {
        val left = pools.filter { it.isNotEmpty() }.map { it.shuffled(random).toMutableList() }.toMutableList()
        val picked = mutableListOf<String>()
        while (picked.size < count && left.isNotEmpty()) {
            val pool = left.random(random)
            val next = pool.removeAt(pool.lastIndex)
            if (pool.isEmpty()) left.remove(pool)
            val fits = picked.isEmpty() || picked.sumOf { it.length + 1 } + next.length <= MAX_LENGTH
            if (fits && next !in picked) picked += next
        }
        return picked
    }
}
