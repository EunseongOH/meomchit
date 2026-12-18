package app.mumchit.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AccountRulesTest {
    @Test fun `닉네임 규칙`() {
        assertEquals(AccountRules.NicknameProblem.TOO_SHORT, AccountRules.nicknameProblem("지"))
        assertEquals(AccountRules.NicknameProblem.BAD_CHARS, AccountRules.nicknameProblem("지훈!"))
        assertEquals(AccountRules.NicknameProblem.BAD_CHARS, AccountRules.nicknameProblem("가나다라마바사아자차카"))
        assertNull(AccountRules.nicknameProblem("지훈"))
    }

    @Test fun `탈퇴 확인 문구는 띄어쓰기를 보지 않아요`() {
        assertTrue(AccountRules.deleteConfirmed("탈퇴 하겠습니다"))
        assertFalse(AccountRules.deleteConfirmed("탈퇴할게요"))
    }

    @Test fun `id_token에서 이름 꺼내기`() {
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"1","nickname":"지훈 😀"}""".toByteArray())
        val name = AccountRules.nameFromIdToken("h.$payload.s")
        assertEquals("지훈 😀", name)
        assertEquals("지훈", AccountRules.suggestNickname(name))
        assertNull(AccountRules.nameFromIdToken("broken"))
    }

    @Test fun `서버 오류 코드 읽기`() {
        assertEquals("NICKNAME_TAKEN", AccountRules.errorCode("""{"error":{"code":"NICKNAME_TAKEN"}}"""))
        assertNull(AccountRules.errorCode("oops"))
    }
}
