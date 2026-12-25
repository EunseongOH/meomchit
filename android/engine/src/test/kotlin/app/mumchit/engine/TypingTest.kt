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

    @Test fun `여러 문장을 이어 쓸 때 지금 쓰는 문장을 알아요`() {
        val list = listOf("우리는 다시 만날 것을 믿습니다", "공원에 꽃을 심는 자유다", "모두 아이였다.")
        assertEquals(0, Typing.currentSentence(list, ""))
        assertEquals(0, Typing.currentSentence(list, "우리는 다시 만날 것을 믿습니"))
        assertEquals(1, Typing.currentSentence(list, "우리는 다시 만날 것을 믿습니다"))
        // 문장 사이에서 줄을 바꿔도 되고, 틀리면 틀린 문장에 머물러요.
        assertEquals(1, Typing.currentSentence(list, "우리는 다시 만날 것을 믿습니다\n공원에 곷을 심는 자유다 모두"))
        assertEquals(2, Typing.currentSentence(list, "우리는 다시 만날 것을 믿습니다 공원에 꽃을 심는 자유다"))
        assertEquals(3, Typing.currentSentence(list, list.joinToString(" ")))
    }

    @Test fun `틀린 글자에서 멈춰요`() {
        assertEquals(3, Typing.matchedPrefix(target, "잠시멈춰"))
        assertFalse(Typing.isDone(target, "잠시 멈추면"))
    }

    @Test fun `한 번에 많이 늘면 붙여넣기로 봐요`() {
        assertTrue(Typing.acceptChange("잠시", "잠시 멈"))
        assertFalse(Typing.acceptChange("", target))
    }

    @Test fun `영어와 일본어 자판이 한 단어씩 넣는 것은 받아요`() {
        assertTrue(Typing.acceptChange("I am ", "I am learning "))
        assertFalse(Typing.acceptChange("", "I am learning"))
        assertTrue(Typing.acceptChange("少し", "少し止まると"))
        assertFalse(Typing.acceptChange("", "少し止まると、本当にやりたいことが見えてくる"))
        assertFalse(Typing.acceptChange("", "하고싶은"))
    }

    @Test fun `전각과 반각 글자를 같게 봐요`() {
        assertTrue(Typing.isDone("15分だけ休んで", "１５分だけ、休んで。"))
    }

    @Test fun `쓰는 도중의 한글과 일본어는 틀렸다고 하지 않아요`() {
        assertFalse(Typing.hasMistake("少し止まると", "少しとま", 2 until 4))
        assertTrue(Typing.hasMistake("少し止まると", "少しとま"))
        assertFalse(Typing.hasMistake(target, "잠시 멈ㅊ", 4 until 5))
        assertTrue(Typing.hasMistake("Hope is", "Hopr", 0 until 4))
    }
}
