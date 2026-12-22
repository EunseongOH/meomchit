package app.mumchit.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** 디자인 캔버스의 글꼴. 기기 글꼴 설정(명조체 등)과 상관없이 같은 모양으로 보여요. 라이선스: docs/licenses/Pretendard-OFL.txt */
val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

private fun Typography.withFamily(f: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = f)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

/** 앱 전체 테마 */
@Composable
fun MumchitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = MumchitColors.Control,
            onPrimary = MumchitColors.White,
            secondary = MumchitColors.Sky,
            background = MumchitColors.White,
            onBackground = MumchitColors.Fg,
            surface = MumchitColors.White,
            onSurface = MumchitColors.Fg,
            onSurfaceVariant = MumchitColors.FgSecondary,
            // Material 기본값의 보라색 계열이 시트, 카드, 내비게이션에 묻어나지 않게 중립색으로 맞춰요.
            surfaceVariant = MumchitColors.Gray100,
            surfaceTint = MumchitColors.White,
            surfaceContainerLowest = MumchitColors.White,
            surfaceContainerLow = MumchitColors.White,
            surfaceContainer = MumchitColors.White,
            surfaceContainerHigh = MumchitColors.White,
            surfaceContainerHighest = MumchitColors.Gray100,
            secondaryContainer = MumchitColors.SelectedBg,
            onSecondaryContainer = MumchitColors.Fg,
            primaryContainer = MumchitColors.SelectedBg,
            onPrimaryContainer = MumchitColors.Fg,
            outline = MumchitColors.Disabled,
            outlineVariant = MumchitColors.Line,
            error = MumchitColors.Critical,
        ),
        typography = Typography().withFamily(Pretendard),
    ) {
        // Android 15부터 화면이 상태 표시줄과 내비게이션 바 아래까지 그려져요(대상 SDK 35 이상에서 강제).
        // 모든 화면이 시스템 바와 키보드에 가리지 않게 여기서 한 번에 여백을 줘요.
        Box(Modifier.fillMaxSize().background(MumchitColors.White).safeDrawingPadding()) { content() }
    }
}
