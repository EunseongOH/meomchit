package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.random.Random

class BookSentenceTest {
    private fun rows(name: String): List<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/classics.xml"))
        val arrays = doc.getElementsByTagName("string-array")
        val array = (0 until arrays.length).map { arrays.item(it) as org.w3c.dom.Element }.first { it.getAttribute("name") == name }
        val items = array.getElementsByTagName("item")
        return (0 until items.length).map { items.item(it).textContent }
    }

    @Test fun `문장과 출처를 나눠 읽어요`() {
        val s = BookSentence.parse("별을 노래하는 마음으로|윤동주|서시|하늘과 바람과 별과 시")
        assertEquals("별을 노래하는 마음으로", s.text)
        assertEquals("윤동주, 서시", s.source)
        assertEquals("윤동주, 서시, 하늘과 바람과 별과 시", s.fullSource)
        assertEquals("한용운, 님의 침묵", BookSentence.parse("문장|한용운|님의 침묵|님의 침묵").fullSource)
        assertEquals("이육사, 청란몽", BookSentence.parse("문장|이육사|청란몽|").fullSource)
        assertNull(BookSentence.parse("멈칫 문장").source)
    }

    @Test fun `고전 문장은 모두 작가와 작품이 있고 겹치지 않아요`() {
        val all = (rows("classic_sentences_korean") + rows("classic_sentences_translated")).map { BookSentence.parse(it) }
        assertTrue(all.isNotEmpty())
        all.forEach {
            assertTrue(it.text, it.author != null && it.work != null)
            assertTrue(it.text, it.text.length <= SentencePick.MAX_LENGTH)
            assertFalse(it.text, "·" in it.text)
        }
        assertEquals(all.size, all.map { it.text }.distinct().size)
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
