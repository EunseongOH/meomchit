package app.mumchit.engine

import android.content.Context

/** 문장 모음의 문장 하나. 책에서 온 문장은 작가와 작품을 함께 가져요. */
data class BookSentence(
    val text: String,
    val author: String? = null,
    val work: String? = null,
    val book: String? = null,
    /** 해외 고전을 멈칫이 직접 옮긴 문장 */
    val translated: Boolean = false,
    /** 영어 문장의 우리말 뜻. 따라 쓰지 않고 보여주기만 해요. */
    val meaning: String? = null,
) {
    /** 따라 쓰는 화면에 보여줄 짧은 출처. "윤동주, 서시" */
    val source: String? get() = listOfNotNull(author, work).joinToString(", ").ifEmpty { null }

    /** 문장 모음 상세에 보여줄 출처. 실린 책이 작품 이름과 다르면 책까지 보여줘요. */
    val fullSource: String? get() = source?.let { s -> if (book == null || book == work) s else "$s, $book" }
}

/**
 * 멈칫이 준비한 문장 전체. [default]는 기본 문장 모음(멈칫 문장, 우리 고전, 해외 고전), [english]는 영어 문장 모음이에요.
 *
 * 고전 문장은 res/raw/classics.txt 한 파일에 있어요. 문자열 리소스(resources.arsc)는 앱 안에 압축 없이 들어가지만
 * 이 파일은 압축돼서 들어가요. 서버에서 받지 않으니 오프라인에서도 바로 나와요.
 */
class SentenceBook(val default: List<BookSentence>, val english: List<BookSentence>) {
    private val byText by lazy { (default + english).associateBy { it.text } }

    fun find(text: String): BookSentence? = byText[text]

    companion object {
        @Volatile private var cached: SentenceBook? = null

        /** 처음 한 번만 파일을 읽고 그다음부터는 메모리에 있는 것을 써요. 엔진이 시작할 때 미리 불러 둬요. */
        fun get(context: Context): SentenceBook = cached ?: synchronized(this) {
            cached ?: load(context.applicationContext).also { cached = it }
        }

        private fun load(context: Context): SentenceBook {
            val own = context.resources.getStringArray(R.array.default_sentences).map { BookSentence(it) }
            // 파일을 못 읽어도 멈칫 문장으로 멈칫 화면은 떠야 해요.
            val classics = runCatching {
                context.resources.openRawResource(R.raw.classics).bufferedReader().useLines { parse(it) }
            }.getOrElse { SentenceBook(emptyList(), emptyList()) }
            return SentenceBook(own + classics.default, classics.english)
        }

        /**
         * classics.txt 형식
         * - `[korean]`, `[translated]`, `[english]`: 묶음 시작
         * - `@작가|작품|실린 책`: 다음 출처가 나올 때까지 아래 문장들의 출처. 실린 책은 비워도 돼요.
         * - 나머지 줄: 문장 하나. 영어 문장은 `문장|우리말 뜻`
         */
        fun parse(lines: Sequence<String>): SentenceBook {
            val default = mutableListOf<BookSentence>()
            val english = mutableListOf<BookSentence>()
            var section = ""
            var source = emptyList<String>()
            for (line in lines) {
                when {
                    line.isBlank() -> Unit
                    line.startsWith('[') -> section = line.trim('[', ']')
                    line.startsWith('@') -> source = line.drop(1).split('|')
                    else -> {
                        val parts = line.split('|')
                        val sentence = BookSentence(
                            text = parts[0], author = source.getOrNull(0), work = source.getOrNull(1), book = source.getOrNull(2),
                            translated = section == "translated", meaning = parts.getOrNull(1),
                        )
                        if (section == "english") english += sentence else default += sentence
                    }
                }
            }
            return SentenceBook(default, english)
        }
    }
}
