package app.mumchit.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class JosaTest {
    @Test fun `받침에 따라 을과 를을 골라요`() {
        assertEquals("인스타그램을", Josa.eulReul("인스타그램", "ko"))
        assertEquals("유튜브를", Josa.eulReul("유튜브", "ko"))
        assertEquals("Chrome를", Josa.eulReul("Chrome", "ko"))
    }

    @Test fun `이와 가`() {
        assertEquals("민지가", Josa.iGa("민지", "ko"))
        assertEquals("지훈이", Josa.iGa("지훈", "ko"))
    }

    @Test fun `과와`() {
        assertEquals("민지와", Josa.gwaWa("민지", "ko"))
        assertEquals("지훈과", Josa.gwaWa("지훈", "ko"))
    }

    @Test fun `한국어 화면이 아니면 조사를 붙이지 않아요`() {
        assertEquals("인스타그램", Josa.eulReul("인스타그램", "en"))
        assertEquals("さくら", Josa.gwaWa("さくら", "ja"))
    }
}
