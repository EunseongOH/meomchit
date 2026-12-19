package app.mumchit.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SocialRulesTest {
    @Test fun `초대 링크에서 코드 꺼내기`() {
        assertEquals("EWCK56YR", SocialRepository.codeFromLink("/i/ewck56yr"))
        assertEquals("EWCK56YR", SocialRepository.codeFromLink("/i/EWCK56YR/"))
        assertNull(SocialRepository.codeFromLink("/i/short"))
        assertNull(SocialRepository.codeFromLink("/other"))
        assertNull(SocialRepository.codeFromLink(null))
        assertEquals("EWCK56YR", SocialRepository.codeFromReferrer("utm_source=x&invite=ewck56yr"))
        assertNull(SocialRepository.codeFromReferrer("utm_source=google-play&utm_medium=organic"))
    }
}
