package app.mumchit.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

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
    ) {
        // Android 15부터 화면이 상태 표시줄과 내비게이션 바 아래까지 그려져요(대상 SDK 35 이상에서 강제).
        // 모든 화면이 시스템 바와 키보드에 가리지 않게 여기서 한 번에 여백을 줘요.
        Box(Modifier.fillMaxSize().background(MumchitColors.White).safeDrawingPadding()) { content() }
    }
}
