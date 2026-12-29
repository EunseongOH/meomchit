package app.mumchit.core.design

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em

import androidx.compose.ui.unit.sp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
    // Pretendard에는 한자가 없어서 일본어는 휴대폰 글꼴을 써요. 줄도 낱말 중간이 아니라 문절에서 바꿔요.
    val japanese = LocalConfiguration.current.locales[0].language == "ja"
    val family = if (japanese) FontFamily.SansSerif else Pretendard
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
        typography = Typography().withFamily(family),
    ) {
        // Android 15부터 화면이 상태 표시줄과 내비게이션 바 아래까지 그려져요(대상 SDK 35 이상에서 강제).
        // 모든 화면이 시스템 바와 키보드에 가리지 않게 여기서 한 번에 여백을 줘요.
        // 글자 크기마다 줄 높이를 비율로 맞춰요. Material 기본(16sp 글자에 24sp 줄)을 그대로 두면
        // 작은 글자는 위아래가 벌어지고 큰 제목은 줄이 좁아져서 위계가 흐려져요.
        val statusBar = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(MumchitColors.White) }
        val statusBarInset = WindowInsets.statusBars
        androidx.compose.runtime.CompositionLocalProvider(
            LocalStatusBarColor provides statusBar,
            // 글자색은 여기서 정하지 않아요. 정하면 버튼 안 글자가 버튼 글자색 대신 이 색을 써서
            // 어두운 버튼에 어두운 글자가 올라가요. 기본 글자색은 LocalContentColor로 줘요.
            androidx.compose.material3.LocalContentColor provides MumchitColors.Fg,
            androidx.compose.material3.LocalTextStyle provides TextStyle(
                fontFamily = family, fontSize = 16.sp, lineHeight = 1.4.em,
                lineBreak = if (japanese) LineBreak.Heading else LineBreak.Unspecified,
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                ),
            ),
        ) {
            Box(Modifier.fillMaxSize().background(MumchitColors.White)
                .drawBehind { drawRect(statusBar.value, size = size.copy(height = statusBarInset.getTop(this).toFloat())) }
                .safeDrawingPadding()) { content() }
        }
    }
}


/**
 * 글자 크기 단계. 당근 Seed의 단계(12, 13, 14, 16, 18, 20, 24)를 따라요.
 * 화면 제목 24 굵게, 시트와 카드 제목 20 굵게, 구역 제목 18 굵게, 본문 16, 보조 14, 설명 13, 작은 글 12.
 */
object MumchitType {
    val Title1 = 24.sp
    val Title2 = 20.sp
    val Title3 = 18.sp
    val Body1 = 16.sp
    val Body2 = 14.sp
    val Caption1 = 13.sp
    val Caption2 = 12.sp
}
