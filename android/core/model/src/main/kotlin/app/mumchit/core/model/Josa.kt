package app.mumchit.core.model

/**
 * 이름 뒤 조사. 앱 이름이나 닉네임처럼 바뀌는 말 뒤에 써요("인스타그램을", "유튜브를").
 * 한글이 아닌 글자로 끝나면 받침 없는 쪽으로 봐요.
 */
object Josa {
    private fun hasBatchim(word: String): Boolean {
        val c = word.trimEnd().lastOrNull() ?: return false
        if (c !in '가'..'힣') return false
        return (c - '가') % 28 != 0
    }

    fun eulReul(word: String) = word + if (hasBatchim(word)) "을" else "를"
    fun iGa(word: String) = word + if (hasBatchim(word)) "이" else "가"
    fun eunNeun(word: String) = word + if (hasBatchim(word)) "은" else "는"
    fun gwaWa(word: String) = word + if (hasBatchim(word)) "과" else "와"
}
