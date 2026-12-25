package app.mumchit.engine

import app.mumchit.core.design.keepWords
import org.junit.Assert.assertEquals
import org.junit.Test

class KeepWordsTest {
    private fun shown(s: String) = keepWords(s).replace('\u2060', '~')

    @Test fun `한글 단어 안만 잇고 띄어쓰기는 그대로 둬요`() {
        assertEquals("반~짝~이~는 금~모~래~빛", shown("반짝이는 금모래빛"))
        assertEquals("살~자~, 뜰~에~는", shown("살자, 뜰에는"))
        assertEquals("30~분~이 사~라~져", shown("30분이 사라져"))
    }

    @Test fun `한글이 없으면 그대로예요`() {
        listOf("Trust thyself: every heart", "とらわれちゃだめだ。", "").forEach { assertEquals(it, keepWords(it)) }
    }
}
