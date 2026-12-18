package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingTest {
    private val target = "잠시 멈추면, 하고 싶은 일이 보여요."

    @Test fun `띄어쓰기와 문장부호는 비교에서 빼요`() {
        assertTrue(Typing.isDone(target, "잠시멈추면 하고싶은 일이 보여요"))
    }

    @Test fun `틀린 글자에서 멈춰요`() {
        assertEquals(3, Typing.matchedPrefix(target, "잠시멈춰"))
        assertFalse(Typing.isDone(target, "잠시 멈추면"))
    }

    @Test fun `한 번에 많이 늘면 붙여넣기로 봐요`() {
        assertTrue(Typing.acceptChange("잠시", "잠시 멈"))
        assertFalse(Typing.acceptChange("", target))
    }
}
