package app.mumchit.core.account

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 서버와 같은 규칙. 순수 함수라 테스트해요. */
object AccountRules {
    /** profile-setup과 같은 닉네임 규칙: 한글, 영문, 숫자 2~10자 */
    private val NICKNAME = Regex("^[가-힣a-zA-Z0-9]{2,10}$")
    const val NICKNAME_MAX = 10

    enum class NicknameProblem { TOO_SHORT, BAD_CHARS }

    fun nicknameProblem(s: String): NicknameProblem? = when {
        s.trim().length < 2 -> NicknameProblem.TOO_SHORT
        !NICKNAME.matches(s.trim()) -> NicknameProblem.BAD_CHARS
        else -> null
    }

    /** 보호자 정보(guardian-answer와 같은 규칙). 번호는 하이픈이나 띄어쓰기가 있어도 돼요. */
    private val GUARDIAN_NAME = Regex("^[가-힣a-zA-Z ]{2,20}$")
    private val MOBILE = Regex("^01[016789][0-9]{7,8}$")
    fun isGuardianName(s: String) = GUARDIAN_NAME.matches(s.trim())
    fun isMobile(s: String) = MOBILE.matches(s.filter(Char::isDigit))

    /** 탈퇴 확인 문구(account-delete와 같아요). 띄어쓰기는 보지 않아요. */
    const val DELETE_CONFIRM = "탈퇴하겠습니다"
    fun deleteConfirmed(typed: String) = typed.filterNot { it.isWhitespace() } == DELETE_CONFIRM

    /** 서버 오류 본문 {"error": {"code": ...}} */
    fun errorCode(body: String): String? = runCatching {
        (Json.parseToJsonElement(body).jsonObject["error"] as? JsonObject)?.get("code")?.jsonPrimitive?.content
    }.getOrNull()
}
