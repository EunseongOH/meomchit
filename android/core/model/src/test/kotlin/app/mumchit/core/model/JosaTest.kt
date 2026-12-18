package app.mumchit.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class JosaTest {
    @Test fun `받침에 따라 을과 를을 골라요`() {
        assertEquals("인스타그램을", Josa.eulReul("인스타그램"))
        assertEquals("유튜브를", Josa.eulReul("유튜브"))
        assertEquals("Chrome를", Josa.eulReul("Chrome"))
    }

    @Test fun `이와 가`() {
        assertEquals("민지가", Josa.iGa("민지"))
        assertEquals("지훈이", Josa.iGa("지훈"))
    }

    @Test fun `과와`() {
        org.junit.Assert.assertEquals("민지와", Josa.gwaWa("민지"))
        org.junit.Assert.assertEquals("지훈과", Josa.gwaWa("지훈"))
    }
}
