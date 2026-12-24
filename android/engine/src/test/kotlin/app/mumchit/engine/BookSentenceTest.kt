package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class BookSentenceTest {
    private val book = File("src/main/res/raw/classics.txt").useLines { SentenceBook.parse(it) }

    @Test fun `문장과 출처를 나눠 읽어요`() {
        val b = SentenceBook.parse(sequenceOf(
            "[korean]", "@윤동주|서시|하늘과 바람과 별과 시", "별을 노래하는 마음으로", "@이육사|청란몽", "꿈은 유쾌한 것",
            "[translated]", "@헤르만 헤세|데미안", "옮긴 문장",
            "[english]", "@Jane Austen|Emma", "Hello.|안녕.",
        ))
        assertEquals(listOf("별을 노래하는 마음으로", "꿈은 유쾌한 것", "옮긴 문장"), b.default.map { it.text })
        assertEquals("윤동주, 서시", b.default[0].source)
        assertEquals("윤동주, 서시, 하늘과 바람과 별과 시", b.default[0].fullSource)
        assertEquals("이육사, 청란몽", b.default[1].fullSource)
        assertEquals(listOf(false, false, true), b.default.map { it.translated })
        assertEquals("Hello.", b.english.single().text)
        assertEquals("안녕.", b.english.single().meaning)
        assertEquals("Jane Austen, Emma", b.find("Hello.")?.source)
        assertNull(BookSentence("멈칫 문장").source)
    }

    @Test fun `고전 문장은 모두 작가와 작품이 있고 겹치지 않아요`() {
        assertEquals(100, book.default.size)
        assertEquals(50, book.english.size)
        val all = book.default + book.english
        all.forEach {
            assertTrue(it.text, !it.author.isNullOrBlank() && !it.work.isNullOrBlank())
            assertTrue(it.text, it.text.length <= SentencePick.MAX_LENGTH)
            assertFalse(it.text, "·" in it.text)
        }
        assertEquals(all.size, all.map { it.text }.distinct().size)
        assertTrue(book.default.all { it.meaning == null })
    }

    @Test fun `영어 문장은 뜻이 있고 자판으로 칠 수 있는 글자만 있어요`() = book.english.forEach { s ->
        assertFalse(s.text, s.meaning.isNullOrBlank())
        assertTrue(s.text, s.text.all { it.code < 128 })
        assertTrue(s.text, Typing.isDone(s.text, s.text.lowercase()))
    }

    @Test fun `영어 문장은 켠 앱에서만 나와요`() {
        fun pools(on: Boolean) = SentencePick.pools("a", true, true, emptyList(), listOf("기본"), sourceEnglish = on, english = listOf("Hi"))
        assertEquals(listOf(listOf("기본")), pools(false))
        assertEquals(listOf(listOf("기본"), listOf("Hi")), pools(true))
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
