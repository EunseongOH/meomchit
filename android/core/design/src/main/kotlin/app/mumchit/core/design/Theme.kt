package app.mumchit.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** 앱 전체 테마. 글꼴(Pretendard)은 폰트 파일을 넣은 뒤 Typography로 바꿔요. */
@Composable
fun MumchitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = MumchitColors.Control,
            onPrimary = MumchitColors.White,
            secondary = MumchitColors.Sky,
            background = MumchitColors.White,
            surface = MumchitColors.White,
            onSurface = MumchitColors.Fg,
            error = MumchitColors.Critical,
        ),
        content = content,
    )
}
