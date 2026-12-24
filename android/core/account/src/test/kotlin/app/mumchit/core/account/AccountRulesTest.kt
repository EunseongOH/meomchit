package app.mumchit.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRulesTest {
    @Test fun `닉네임 규칙`() {
        assertEquals(AccountRules.NicknameProblem.TOO_SHORT, AccountRules.nicknameProblem("지"))
        assertEquals(AccountRules.NicknameProblem.BAD_CHARS, AccountRules.nicknameProblem("지훈!"))
        assertEquals(AccountRules.NicknameProblem.BAD_CHARS, AccountRules.nicknameProblem("가나다라마바사아자차카"))
        assertNull(AccountRules.nicknameProblem("지훈"))
        assertNull(AccountRules.nicknameProblem("さくら"))
        assertNull(AccountRules.nicknameProblem("佐々木ケイ"))
        assertEquals(AccountRules.NicknameProblem.BAD_CHARS, AccountRules.nicknameProblem("さくら。"))
    }

    @Test fun `보호자 이름과 이메일`() {
        assertTrue(AccountRules.isGuardianName("김민지"))
        assertFalse(AccountRules.isGuardianName("김"))
        assertTrue(AccountRules.isEmail("mom@naver.com"))
        assertTrue(AccountRules.isEmail(" Mom.Kim@mail.example.co.kr "))
        assertFalse(AccountRules.isEmail("mom@naver"))
        assertFalse(AccountRules.isEmail("naver.com"))
    }

    @Test fun `서버 오류 코드 읽기`() {
        assertEquals("NICKNAME_TAKEN", AccountRules.errorCode("""{"error":{"code":"NICKNAME_TAKEN"}}"""))
        assertNull(AccountRules.errorCode("oops"))
    }
}
