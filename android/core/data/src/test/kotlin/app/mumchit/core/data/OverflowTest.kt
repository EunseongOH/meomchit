package app.mumchit.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverflowTest {
    private fun app(p: String) = RestrictedAppEntity(pkg = p, label = p, addedAt = 0)

    @Test fun `도전 앱은 세지 않고 한도를 넘으면 골라요`() {
        val apps = listOf(app("a"), app("b"), app("c"), app("d"))
        assertTrue(Overflow.needsAppChoice(apps, emptySet(), 3))
        assertFalse(Overflow.needsAppChoice(apps, setOf("d"), 3))
        assertFalse(Overflow.needsAppChoice(apps, emptySet(), null))
    }

    @Test fun `오래된 문장부터 꺼요`() {
        val list = (1..7).map { SentenceEntity("s$it", "t", createdAt = it.toLong()) }
        assertEquals(listOf("s1", "s2"), Overflow.sentencesToDisable(list, 5))
    }
}
