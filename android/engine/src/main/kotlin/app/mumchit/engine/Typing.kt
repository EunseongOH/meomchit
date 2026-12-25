package app.mumchit.engine

import java.text.Normalizer

/**
 * 문장 따라 쓰기 비교. 띄어쓰기와 문장부호는 빼고 비교해요(기능 명세 4.2). 영어는 대문자와 소문자를,
 * 일본어 자판에서 섞이기 쉬운 전각과 반각 글자(１５와 15)를 같게 봐요.
 * 지금까지 맞게 쓴 글자 수를 돌려줘요. 틀린 글자에서 더 나가지 않아요.
 */
object Typing {
    /** 영어는 단어를 밀어서 쓰거나 추천 단어를 고르면 한 번에 들어와요. */
    private const val LATIN_WORD_MAX = 20

    /** 일본어는 변환 후보를 고르면 여러 글자가 한 번에 들어와요. */
    private const val JAPANESE_WORD_MAX = 10

    private fun normalize(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).filter { it.isLetterOrDigit() }.lowercase()

    fun matchedPrefix(target: String, typed: String): Int {
        val t = normalize(target)
        val u = normalize(typed)
        var i = 0
        while (i < t.length && i < u.length && t[i] == u[i]) i++
        return i
    }

    /** 여러 문장을 이어 쓸 때 지금 쓰는 문장의 순서(0부터). 다 썼으면 문장 수와 같아요. */
    fun currentSentence(sentences: List<String>, typed: String): Int {
        val matched = matchedPrefix(sentences.joinToString(" "), typed)
        var end = 0
        return sentences.count { s -> end += length(s); end <= matched }
    }

    /** 비교에 쓰는 글자 수(띄어쓰기와 문장부호 빼고) */
    fun length(s: String) = normalize(s).length

    fun isDone(target: String, typed: String): Boolean {
        val t = normalize(target)
        return t.isNotEmpty() && normalize(typed) == t
    }

    /**
     * 틀린 글자가 있는지. [composing]은 자판이 아직 확정하지 않은 자리예요.
     * 한글과 일본어는 쓰는 도중에 다른 글자로 보여서("멈ㅊ", "いま") 확정된 뒤에만 틀렸다고 해요.
     */
    fun hasMistake(target: String, typed: String, composing: IntRange? = null): Boolean {
        val latinOnly = target.none { it.isLetter() && !it.isLatin() }
        val settled = if (composing == null || latinOnly) typed else typed.removeRange(composing.first.coerceIn(0, typed.length), (composing.last + 1).coerceIn(0, typed.length))
        return matchedPrefix(target, settled) < length(settled)
    }

    /**
     * 붙여넣기 막기: 한 번에 두 글자 넘게 늘면 받지 않아요(한글 조합은 한 번에 1~2글자).
     * 영어와 일본어 자판은 단어를 통째로 넣기도 해서, 띄어쓰기 없는 한 단어까지는 받아요.
     */
    fun acceptChange(old: String, new: String): Boolean {
        if (new.length - old.length <= 2) return true
        val start = old.commonPrefixWith(new).length
        val end = old.substring(start).commonSuffixWith(new.substring(start)).length
        val added = new.substring(start, new.length - end).trim()
        if (added.any { it.isWhitespace() }) return false
        val letters = added.filter { it.isLetter() }
        return when {
            letters.any { it in '가'..'힣' || it in 'ㄱ'..'ㆎ' } -> false
            letters.all { it.isLatin() } -> added.length <= LATIN_WORD_MAX
            else -> added.length <= JAPANESE_WORD_MAX
        }
    }

    private fun Char.isLatin() = code < 0x250
}
