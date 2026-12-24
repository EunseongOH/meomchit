package app.mumchit.feature.sentences

import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.SentencePackId
import app.mumchit.engine.BookSentence

/** 내 문장 규칙. 순수 함수라 테스트해요. */
object SentenceRules {
    /** 기능 명세: 내 문장은 100자까지 */
    const val MAX_CHARS = 100

    fun canSave(text: String) = text.isNotBlank() && text.length <= MAX_CHARS

    /** 켜둔 문장 수. 한도(Gate sentences.max)는 켜둔 문장에만 적용해요. */
    fun enabledCount(list: List<SentenceEntity>) = list.count { it.enabled }

    /** 고른 앱 목록을 저장 값으로. 비어 있으면 모든 앱(null). */
    fun pkgsValue(selected: Set<String>): String? = if (selected.isEmpty()) null else selected.sorted().joinToString(",")

    /** 내 문장과 문장 모음을 통틀어 하나는 켜 둬야 해요. 지금 켜진 것이 둘 이상일 때만 끌 수 있어요. */
    fun canTurnOff(mine: List<SentenceEntity>, packs: Set<SentencePackId>) = enabledCount(mine) + packs.size > 1

    /** 문장 모음 하나를 켜거나 끈 뒤 저장할 값 */
    fun toggled(packs: Set<SentencePackId>, id: SentencePackId): Set<String> = (if (id in packs) packs - id else packs + id).map { it.key }.toSet()
}

/** 문장 모음 상세의 작가 고르기 하나. author가 null이면 한 문장뿐인 작가를 모은 "그 밖의 작가"예요. */
data class AuthorFilter(val author: String?, val count: Int, private val authors: Set<String>) {
    fun matches(s: BookSentence) = s.author in authors

    companion object {
        fun of(sentences: List<BookSentence>): List<AuthorFilter> {
            val counts = sentences.mapNotNull { it.author }.groupingBy { it }.eachCount()
            val (many, single) = counts.entries.partition { it.value > 1 }
            return many.map { AuthorFilter(it.key, it.value, setOf(it.key)) } +
                listOfNotNull(single.takeIf { it.isNotEmpty() }?.let { l -> AuthorFilter(null, l.size, l.map { it.key }.toSet()) })
        }
    }
}
