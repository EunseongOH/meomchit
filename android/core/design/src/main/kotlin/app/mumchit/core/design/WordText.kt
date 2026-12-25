package app.mumchit.core.design

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit

/** 보이지 않는 글자. 이 자리에서는 줄이 바뀌지 않아요. */
private const val WORD_JOINER = '\u2060'

/**
 * 한글 단어 안에서 줄이 바뀌지 않게 글자 사이를 이어요. 띄어쓰기에서만 줄이 바뀌고, 한 단어가 한 줄보다 길 때만 단어 안에서 바뀌어요.
 * 안드로이드는 휴대폰에 따라 한글을 글자 단위로 끊어서("금모래/빛") 직접 막아요. 한글이 없는 글은 그대로예요.
 * 화면에 그릴 때만 써요. 저장하거나 비교하는 글에는 넣지 않아요.
 */
fun keepWords(s: String): String {
    if (s.none { it.isHangul() }) return s
    return buildString(s.length * 2) {
        s.forEachIndexed { i, c ->
            val before = s.getOrNull(i - 1)
            if (before != null && !before.isWhitespace() && !c.isWhitespace() && (before.isHangul() || c.isHangul())) append(WORD_JOINER)
            append(c)
        }
    }
}

private fun Char.isHangul() = this in '가'..'힣' || this in 'ㄱ'..'ㆎ'

/** 문장처럼 여러 줄로 읽는 글. 한글은 단어 단위로 줄이 바뀌고, 화면 읽어 주기에는 원래 글을 알려줘요. */
@Composable
fun WordText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = remember(text) { keepWords(text) },
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
        fontSize = fontSize, lineHeight = lineHeight, color = color, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines,
    )
}
