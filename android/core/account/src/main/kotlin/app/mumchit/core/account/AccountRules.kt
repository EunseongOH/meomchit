package app.mumchit.core.account

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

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

    /** 탈퇴 확인 문구(account-delete와 같아요). 띄어쓰기는 보지 않아요. */
    const val DELETE_CONFIRM = "탈퇴하겠습니다"
    fun deleteConfirmed(typed: String) = typed.filterNot { it.isWhitespace() } == DELETE_CONFIRM

    /** id_token의 payload에서 이름을 꺼내요(카카오 OIDC의 nickname, 구글의 name). 서명 검사는 서버가 해요. */
    fun nameFromIdToken(idToken: String): String? = runCatching {
        val payload = idToken.split('.')[1]
        val text = String(Base64.getUrlDecoder().decode(payload.padEnd((payload.length + 3) / 4 * 4, '=')))
        val obj = Json.parseToJsonElement(text).jsonObject
        (obj["nickname"] ?: obj["name"])?.jsonPrimitive?.content
    }.getOrNull()

    /** 닉네임 칸에 넣을 값: 규칙에 맞는 글자만 남기고 10자로 잘라요. */
    fun suggestNickname(name: String?): String = name.orEmpty().filter { it.isLetterOrDigit() }.take(NICKNAME_MAX)

    /** 서버 오류 본문 {"error": {"code": ...}} */
    fun errorCode(body: String): String? = runCatching {
        (Json.parseToJsonElement(body).jsonObject["error"] as? JsonObject)?.get("code")?.jsonPrimitive?.content
    }.getOrNull()
}
