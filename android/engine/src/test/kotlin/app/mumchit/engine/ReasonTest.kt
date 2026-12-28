package app.mumchit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasonTest {
    @Test fun `직접 쓴 글은 기타일 때만 앞뒤 빈칸을 빼고 저장해요`() {
        assertEquals("택배 확인", Reason(Reason.OTHER, " 택배 확인 ").savedNote)
        assertNull(Reason(Reason.OTHER, "  ").savedNote)
        assertNull(Reason("work", "남은 글").savedNote)
    }
}
