package app.mumchit.core.design

import androidx.compose.ui.graphics.Color

/** 디자인 캔버스의 색 토큰. 이름은 캔버스와 같게 써요. */
object MumchitColors {
    val Fg = Color(0xFF1A1C20)
    val FgSecondary = Color(0xFF555D6D)
    /** 흰 바탕 4.9:1. 설명과 보조 글자. (예전 #868B94는 3.4:1이라 작은 글자 기준에 못 미쳤어요) */
    val FgTertiary = Color(0xFF6B717C)
    val Sky = Color(0xFF4FD6F8)
    val SkyText = Color(0xFF007AA3)
    val SelectedBg = Color(0xFFEFFBFF)
    /** 하늘색 카드 바탕과 그 위의 글자(5.6:1) */
    val SkyCard = Color(0xFFE3F8FE)
    val SkyCardText = Color(0xFF00678A)
    /** 스위치, 체크박스. 흰 바탕 3.8:1(화면 요소 기준 3:1 이상) */
    val Control = Color(0xFF0A8FB3)
    val NeutralCta = Color(0xFF2A3038)
    /** 되돌릴 수 없는 동작과 오류에만 써요. */
    val Critical = Color(0xFFFA342C)
    val CriticalText = Color(0xFFE0281F)
    val Kakao = Color(0xFFFEE500)
    val White = Color(0xFFFFFFFF)
    val Gray50 = Color(0xFFF7F8F9)
    val Gray100 = Color(0xFFF3F4F5)
    val Line = Color(0xFFEEEFF1)
    val Disabled = Color(0xFFD1D3D8)

    // 버튼 상태(Seed 방식: 기본, 누름, 비활성). 대비는 모두 기본 상태 글자 4.5:1 이상이에요.
    val NeutralCtaPressed = Color(0xFF14181D)
    val SkyPressed = Color(0xFF2CC7EE)
    val WeakPressed = Color(0xFFE4E6E9)
    val DisabledBg = Color(0xFFEEEFF1)
    val DisabledFg = Color(0xFF8A8F98)
    /** 되돌릴 수 없는 동작 버튼. 빨간 바탕 대신 붉은 기가 도는 흰 바탕에 붉은 글자(5.7:1). */
    val CriticalWeakBg = Color(0xFFFDF1EF)
    val CriticalWeakPressed = Color(0xFFF8E1DE)
    val CriticalWeakFg = Color(0xFFB8261D)
    val GradientTop = Color(0xFFC6F2FF)
    val GradientMid = Color(0xFFE8FAFF)
}
