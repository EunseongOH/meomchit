package app.mumchit.feature.sentences

import app.mumchit.core.data.SentenceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceRulesTest {
    @Test fun `빈 문장과 긴 문장은 저장하지 않아요`() {
        assertFalse(SentenceRules.canSave("  "))
        assertFalse(SentenceRules.canSave("가".repeat(SentenceRules.MAX_CHARS + 1)))
        assertTrue(SentenceRules.canSave("지금 이게 제일 중요해?"))
    }

    @Test fun `켜둔 문장만 세요`() {
        val list = listOf(SentenceEntity("1", "a"), SentenceEntity("2", "b", enabled = false))
        assertEquals(1, SentenceRules.enabledCount(list))
    }

    @Test fun `앱을 고르지 않으면 모든 앱`() {
        assertNull(SentenceRules.pkgsValue(emptySet()))
        assertEquals("a,b", SentenceRules.pkgsValue(setOf("b", "a")))
        assertTrue(SentenceEntity("1", "x", pkgs = "a,b").appliesTo("b"))
    }

    @Test fun `마지막 하나는 끌 수 없어요`() {
        val on = app.mumchit.core.data.SentenceEntity("1", "내 문장")
        val basic = app.mumchit.core.data.SentencePackId.BASIC
        assertEquals(false, SentenceRules.canTurnOff(emptyList(), setOf(basic)))
        assertEquals(false, SentenceRules.canTurnOff(listOf(on, on.copy(id = "2", enabled = false)), emptySet()))
        assertEquals(true, SentenceRules.canTurnOff(listOf(on), setOf(basic)))
        assertEquals(emptySet<String>(), SentenceRules.toggled(setOf(basic), basic))
        assertEquals(setOf("basic"), SentenceRules.toggled(emptySet(), basic))
    }

    @Test fun `한 문장뿐인 작가는 그 밖의 작가로 모아요`() {
        fun s(text: String, author: String) = app.mumchit.engine.BookSentence(text, author)
        val list = listOf(s("1", "가"), s("2", "나"), s("3", "가"), s("4", "다"))
        val filters = AuthorFilter.of(list)
        assertEquals(listOf("가" to 2, null to 2), filters.map { it.author to it.count })
        assertEquals(listOf("2", "4"), list.filter(filters.last()::matches).map { it.text })
    }
}
