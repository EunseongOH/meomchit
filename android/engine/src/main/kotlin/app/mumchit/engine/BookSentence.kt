package app.mumchit.engine

import android.content.Context
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.SentencePackId

/** 화면에 보여줄 문장 모음 이름 */
val SentencePackId.nameRes: Int get() = when (this) {
    SentencePackId.BASIC -> R.string.pack_basic
    SentencePackId.KOREAN -> R.string.pack_korean
    SentencePackId.WORLD -> R.string.pack_world
    SentencePackId.JAPANESE -> R.string.pack_japanese
    SentencePackId.ENGLISH -> R.string.pack_english
}

/** 문장 모음의 문장 하나. 책에서 온 문장은 작가와 작품을 함께 가져요. */
data class BookSentence(
    val text: String,
    val author: String? = null,
    val work: String? = null,
    val book: String? = null,
    /** 외국어 문장의 뜻(앱 언어로). 따라 쓰지 않고 보여주기만 해요. */
    val meaning: String? = null,
) {
    /** 따라 쓰는 화면에 보여줄 짧은 출처. "윤동주, 서시", 일본어 작품은 "夏目漱石『草枕』" */
    val source: String? get() = listOfNotNull(author, work).joinToString(if (work?.startsWith('『') == true) "" else ", ").ifEmpty { null }

    /** 작가별로 묶은 목록에 보여줄 작품. 실린 책이 작품 이름과 다르면 책까지 보여줘요. */
    val workLine: String? get() = if (book == null || book == work) work else listOfNotNull(work, book).joinToString(", ")
}

/**
 * 멈칫이 준비한 문장 전체.
 *
 * 고전 문장은 언어마다 classics.txt 한 파일에 있어요(res/raw는 영어, raw-ko는 한국어, raw-ja는 일본어). 문자열 리소스(resources.arsc)는 앱 안에 압축 없이 들어가지만
 * 이 파일은 압축돼서 들어가요. 서버에서 받지 않으니 오프라인에서도 바로 나와요.
 */
class SentenceBook(private val packs: Map<SentencePackId, List<BookSentence>>) {
    private val byText by lazy { packs.values.flatten().associateBy { it.text } }

    operator fun get(id: SentencePackId): List<BookSentence> = packs[id].orEmpty()

    fun sentences(ids: Set<SentencePackId>): List<BookSentence> = SentencePackId.entries.filter { it in ids }.flatMap { this[it] }

    fun find(text: String): BookSentence? = byText[text]

    companion object {
        @Volatile private var cached: Pair<String, SentenceBook>? = null

        /** 처음 한 번만 파일을 읽고 그다음부터는 메모리에 있는 것을 써요. 언어를 바꾸면 다시 읽어요. 엔진이 시작할 때 미리 불러 둬요. */
        fun get(context: Context): SentenceBook {
            val language = AppLanguage.of(context)
            return (hit(language) ?: synchronized(this) { hit(language) ?: load(context).also { cached = language to it } })
        }

        private fun hit(language: String) = cached?.takeIf { it.first == language }?.second

        private fun load(context: Context): SentenceBook {
            val basic = context.resources.getStringArray(R.array.default_sentences).map { BookSentence(it) }
            // 파일을 못 읽어도 기본 문장으로 멈칫 화면은 떠야 해요.
            val classics = runCatching {
                context.resources.openRawResource(R.raw.classics).bufferedReader().useLines { parse(it) }
            }.getOrElse { SentenceBook(emptyMap()) }
            return SentenceBook(classics.packs + (SentencePackId.BASIC to basic))
        }

        /**
         * classics.txt 형식
         * - `[korean]`처럼 SentencePackId의 key를 대괄호로 감싼 줄: 묶음 시작
         * - `@작가|작품|실린 책`: 다음 출처가 나올 때까지 아래 문장들의 출처. 실린 책은 비워도 돼요.
         * - 나머지 줄: 문장 하나. 외국어 문장은 `문장|뜻`
         */
        fun parse(lines: Sequence<String>): SentenceBook {
            val packs = mutableMapOf<SentencePackId, MutableList<BookSentence>>()
            var pack: MutableList<BookSentence>? = null
            var source = emptyList<String>()
            for (line in lines) {
                when {
                    line.isBlank() -> Unit
                    line.startsWith('[') -> pack = SentencePackId.of(line.trim('[', ']'))?.let { packs.getOrPut(it) { mutableListOf() } }
                    line.startsWith('@') -> source = line.drop(1).split('|')
                    else -> {
                        val parts = line.split('|')
                        pack?.add(BookSentence(parts[0], source.getOrNull(0), source.getOrNull(1), source.getOrNull(2), meaning = parts.getOrNull(1)))
                    }
                }
            }
            return SentenceBook(packs)
        }
    }
}
