package app.mumchit.core.data

import app.mumchit.core.data.SentencePackId.BASIC
import app.mumchit.core.data.SentencePackId.Companion.DEFAULT_ON
import app.mumchit.core.data.SentencePackId.ENGLISH
import org.junit.Assert.assertEquals
import org.junit.Test

class SentencePackIdTest {
    private fun app(p: String, default: Boolean, english: Boolean) =
        RestrictedAppEntity(pkg = p, label = p, addedAt = 0, sourceDefault = default, sourceEnglish = english)

    @Test fun `고른 적이 없으면 영어만 꺼져 있어요`() = assertEquals(DEFAULT_ON, SentencePackId.enabled(null, emptyList()))

    @Test fun `예전에 앱마다 고른 값을 이어받아요`() {
        assertEquals(DEFAULT_ON + ENGLISH, SentencePackId.enabled(null, listOf(app("a", true, false), app("b", false, true))))
        assertEquals(emptySet<SentencePackId>(), SentencePackId.enabled(null, listOf(app("a", false, false))))
    }

    @Test fun `문장 탭에서 고른 값이 먼저예요`() {
        assertEquals(setOf(BASIC), SentencePackId.enabled(setOf("basic", "없는 모음"), listOf(app("a", true, true))))
        assertEquals(emptySet<SentencePackId>(), SentencePackId.enabled(emptySet(), emptyList()))
    }
}
