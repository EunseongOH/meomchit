package app.mumchit.engine

import app.mumchit.core.data.SentencePackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class BookSentenceTest {
    private fun read(folder: String) = File("src/main/res/$folder/classics.txt").useLines { SentenceBook.parse(it) }
    private val book = read("raw-ko")
    private val english = read("raw")
    private val japanese = read("raw-ja")

    @Test fun `문장과 출처를 나눠 읽어요`() {
        val b = SentenceBook.parse(sequenceOf(
            "[korean]", "@윤동주|서시|하늘과 바람과 별과 시", "별을 노래하는 마음으로", "@이육사|청란몽", "꿈은 유쾌한 것",
            "[world]", "@헤르만 헤세|데미안", "옮긴 문장",
            "[english]", "@Jane Austen|Emma", "Hello.|안녕.",
        ))
        val korean = b[SentencePackId.KOREAN]
        assertEquals(listOf("별을 노래하는 마음으로", "꿈은 유쾌한 것"), korean.map { it.text })
        assertEquals("윤동주, 서시", korean[0].source)
        assertEquals("서시, 하늘과 바람과 별과 시", korean[0].workLine)
        assertEquals("청란몽", korean[1].workLine)
        assertEquals(listOf("옮긴 문장"), b[SentencePackId.WORLD].map { it.text })
        assertEquals("안녕.", b[SentencePackId.ENGLISH].single().meaning)
        assertEquals("Jane Austen, Emma", b.find("Hello.")?.source)
        assertEquals(listOf("옮긴 문장", "Hello."), b.sentences(setOf(SentencePackId.ENGLISH, SentencePackId.WORLD)).map { it.text })
        assertNull(BookSentence("멈칫 문장").source)
        assertNull(BookSentence("멈칫 문장").workLine)
    }

    @Test fun `고전 문장은 모두 작가와 작품이 있고 겹치지 않아요`() {
        val classics = listOf(SentencePackId.KOREAN, SentencePackId.WORLD, SentencePackId.ENGLISH)
        classics.forEach { assertEquals(50, book[it].size) }
        val all = classics.flatMap { book[it] }
        all.forEach {
            assertTrue(it.text, !it.author.isNullOrBlank() && !it.work.isNullOrBlank())
            assertTrue(it.text, it.text.length <= SentencePick.MAX_LENGTH)
            assertFalse(it.text, "·" in it.text)
        }
        assertEquals(all.size, all.map { it.text }.distinct().size)
    }

    @Test fun `언어마다 그 언어에서 고를 수 있는 모음만 들어 있어요`() {
        assertEquals(50, english[SentencePackId.ENGLISH].size)
        assertEquals(50, japanese[SentencePackId.ENGLISH].size)
        assertTrue(japanese[SentencePackId.JAPANESE].size >= 40)
        listOf("ko" to book, "en" to english, "ja" to japanese).forEach { (language, b) ->
            val books = SentencePackId.available(language) - SentencePackId.BASIC
            assertEquals(books, SentencePackId.entries.filter { b[it].isNotEmpty() }.toSet())
        }
        // 한국어 뜻은 한국어 앱에만 있어요.
        val hangul = Regex("[가-힣]")
        listOf(english, japanese).forEach { b ->
            SentencePackId.entries.flatMap { b[it] }.forEach { assertFalse(it.text, hangul.containsMatchIn(it.text + it.meaning.orEmpty() + it.source.orEmpty())) }
        }
        assertTrue(english[SentencePackId.ENGLISH].all { it.meaning == null })
        assertTrue(japanese[SentencePackId.ENGLISH].none { it.meaning.isNullOrBlank() })
    }

    @Test fun `일본 문장은 출처를 겹낫표로 이어 쓰고 길이를 넘지 않아요`() {
        val list = japanese[SentencePackId.JAPANESE]
        assertEquals("夏目漱石『草枕』", list.first().source)
        list.forEach {
            assertTrue(it.text, !it.author.isNullOrBlank() && !it.work.isNullOrBlank())
            assertTrue(it.text, it.text.length <= SentencePick.MAX_LENGTH)
            assertTrue(it.text, Typing.isDone(it.text, it.text))
        }
        assertEquals(list.size, list.map { it.text }.distinct().size)
    }

    @Test fun `영어 문장은 뜻이 있고 자판으로 칠 수 있는 글자만 있어요`() = book[SentencePackId.ENGLISH].forEach { s ->
        assertFalse(s.text, s.meaning.isNullOrBlank())
        assertTrue(s.text, s.text.all { it.code < 128 })
        assertTrue(s.text, Typing.isDone(s.text, s.text.lowercase()))
    }

    @Test fun `이어 쓰는 문장은 길이를 넘지 않고 하나는 꼭 나와요`() {
        val pools = listOf(List(20) { "가".repeat(45) + it })
        repeat(20) { assertEquals(2, SentencePick.pick(pools, 3, Random(it)).size) }
        assertEquals(1, SentencePick.pick(listOf(listOf("가".repeat(150), "나".repeat(150))), 3).size)
    }

    @Test fun `기본 문장이 많아도 내 문장이 절반쯤 나와요`() {
        val pools = listOf(listOf("내 문장"), List(100) { "기본 $it" })
        val random = Random(1)
        val mine = (1..1000).count { SentencePick.pick(pools, 1, random) == listOf("내 문장") }
        assertTrue("$mine", mine in 400..600)
    }

    @Test fun `최근 문장은 빼고, 모자라면 다시 써요`() {
        val pools = listOf(listOf("내 문장"), listOf("기본 1", "기본 2"))
        assertEquals(listOf(listOf("기본 1", "기본 2")), SentencePick.fresh(pools, listOf("내 문장"), 1))
        assertEquals(pools, SentencePick.fresh(pools, listOf("내 문장", "기본 1"), 2))
    }
}
