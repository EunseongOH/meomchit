package app.mumchit.core.account

import android.content.Context

/**
 * 준비된 응원과 내기. 서버에는 글 대신 번호(preset:cheer.1)를 보내고, 보는 사람의 언어로 보여줘요.
 * 일본어로 쓰는 사람과는 준비된 표현만 주고받아요(서버가 확인해요).
 */
enum class Presets(private val key: String, private val list: Int) {
    CHEER("cheer", R.array.cheer_presets),
    BET("bet", R.array.bet_presets);

    fun all(context: Context): List<String> = context.resources.getStringArray(list).toList()

    /** 준비된 표현과 같은 글이면 번호로 바꿔요. */
    fun encode(context: Context, text: String): String =
        all(context).indexOf(text).let { if (it >= 0) "$PREFIX$key.${it + 1}" else text }

    /** 번호면 이 휴대폰의 언어로 바꿔요. 이 앱이 모르는 새 번호면 null이에요. */
    fun decode(context: Context, text: String): String? =
        if (!text.startsWith(PREFIX)) text
        else text.removePrefix("$PREFIX$key.").toIntOrNull()?.let { all(context).getOrNull(it - 1) }

    private companion object { const val PREFIX = "preset:" }
}
