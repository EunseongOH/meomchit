package app.mumchit.engine

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource

/** 기본 문장 모음의 문장 하나. 책에서 온 문장은 작가와 작품을 함께 가져요. */
data class BookSentence(
    val text: String,
    val author: String? = null,
    val work: String? = null,
    val book: String? = null,
    /** 해외 고전을 멈칫이 직접 옮긴 문장 */
    val translated: Boolean = false,
) {
    /** 따라 쓰는 화면에 보여줄 짧은 출처. "윤동주, 서시" */
    val source: String? get() = listOfNotNull(author, work).joinToString(", ").ifEmpty { null }

    /** 문장 모음 상세에 보여줄 출처. 실린 책이 작품 이름과 다르면 책까지 보여줘요. */
    val fullSource: String? get() = source?.let { s -> if (book == null || book == work) s else "$s, $book" }

    companion object {
        /** 형식: 문장|작가|작품|실린 책. 뒤쪽은 비워도 돼요. */
        fun parse(row: String, translated: Boolean = false): BookSentence {
            val parts = row.split('|').map { it.trim() }
            fun part(i: Int) = parts.getOrNull(i)?.ifEmpty { null }
            return BookSentence(parts[0], part(1), part(2), part(3), translated)
        }
    }
}

/** 기본 문장 모음 전체: 멈칫 문장, 우리 고전, 해외 고전 */
@Composable
fun defaultSentencePack(): List<BookSentence> =
    stringArrayResource(R.array.default_sentences).map { BookSentence.parse(it) } +
        stringArrayResource(R.array.classic_sentences_korean).map { BookSentence.parse(it) } +
        stringArrayResource(R.array.classic_sentences_translated).map { BookSentence.parse(it, translated = true) }
