package app.mumchit.core.model

import java.util.Locale

/**
 * 이름 뒤 조사. 앱 이름이나 닉네임처럼 바뀌는 말 뒤에 써요("인스타그램을", "유튜브를").
 * 한글이 아닌 글자로 끝나면 받침 없는 쪽으로 봐요. 화면이 한국어가 아니면 이름만 그대로 돌려줘요.
 */
object Josa {
    private fun attach(word: String, language: String, withBatchim: String, without: String): String {
        if (language != Locale.KOREAN.language) return word
        val c = word.trimEnd().lastOrNull()
        val batchim = c != null && c in '가'..'힣' && (c - '가') % 28 != 0
        return word + if (batchim) withBatchim else without
    }

    private fun current() = Locale.getDefault().language

    fun eulReul(word: String, language: String = current()) = attach(word, language, "을", "를")
    fun iGa(word: String, language: String = current()) = attach(word, language, "이", "가")
    fun eunNeun(word: String, language: String = current()) = attach(word, language, "은", "는")
    fun gwaWa(word: String, language: String = current()) = attach(word, language, "과", "와")
}
