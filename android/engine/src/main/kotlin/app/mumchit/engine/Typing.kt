package app.mumchit.engine

/**
 * 문장 따라 쓰기 비교. 띄어쓰기와 문장부호는 빼고 비교해요(기능 명세 4.2). 영어는 대문자와 소문자를 같게 봐요.
 * 지금까지 맞게 쓴 글자 수를 돌려줘요. 틀린 글자에서 더 나가지 않아요.
 */
object Typing {
    private fun normalize(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()

    fun matchedPrefix(target: String, typed: String): Int {
        val t = normalize(target)
        val u = normalize(typed)
        var i = 0
        while (i < t.length && i < u.length && t[i] == u[i]) i++
        return i
    }

    /** 비교에 쓰는 글자 수(띄어쓰기와 문장부호 빼고) */
    fun length(s: String) = normalize(s).length

    fun isDone(target: String, typed: String): Boolean {
        val t = normalize(target)
        return t.isNotEmpty() && normalize(typed) == t
    }

    /** 붙여넣기 막기: 한 번에 두 글자 넘게 늘면 받지 않아요(한글 조합은 한 번에 1~2글자). */
    fun acceptChange(old: String, new: String): Boolean = new.length - old.length <= 2
}
