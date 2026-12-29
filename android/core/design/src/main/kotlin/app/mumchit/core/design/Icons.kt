package app.mumchit.core.design

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 멈칫 선 아이콘. 하단 내비게이션과 같은 굵기(1.8)와 둥근 끝으로 맞춰요.
 * 경로는 Lucide(ISC 라이선스, docs/licenses/Lucide-ISC.txt)를 바탕으로 해요.
 */
enum class MIcon(vararg val paths: String) {
    ChevronRight("m9 18 6-6-6-6"),
    ArrowLeft("m12 19-7-7 7-7", "M19 12H5"),
    Check("M20 6 9 17l-5-5"),
    Plus("M5 12h14", "M12 5v14"),
    Minus("M5 12h14"),
    Info("M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0z", "M12 16v-4", "M12 8h.01"),
    Settings(
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        "M15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0z",
    ),
    EyeOff(
        "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
        "M14.084 14.158a3 3 0 0 1-4.242-4.242",
        "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
        "m2 2 20 20",
    ),
    Refresh("M3 12a9 9 0 0 1 15-6.7L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-15 6.7L3 16", "M3 21v-5h5"),
    Phone("M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 18h.01"),
    Users("M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2", "M22 21v-2a4 4 0 0 0-3-3.87", "M16 3.13a4 4 0 0 1 0 7.75", "M13 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0z"),
    Shield("M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"),
    Globe("M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0z", "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20", "M2 12h20"),
    Alert("M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0z", "M12 8v4", "M12 16h.01"),
    More("M13 12a1 1 0 1 1-2 0 1 1 0 1 1 2 0z", "M20 12a1 1 0 1 1-2 0 1 1 0 1 1 2 0z", "M6 12a1 1 0 1 1-2 0 1 1 0 1 1 2 0z"),
    ;

    fun vector(): ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}

/** 선 아이콘 하나. 색은 tint로 줘요(경로는 검정으로 그리고 tint가 덮어요). */
@Composable
fun UiIcon(icon: MIcon, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, contentDescription: String? = null) {
    val v = remember(icon) { icon.vector() }
    Icon(v, contentDescription = contentDescription, tint = tint, modifier = modifier.size(size))
}
