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
}
