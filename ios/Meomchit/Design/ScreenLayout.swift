import SwiftUI

/// 창 너비에 따라 달라지는 값. 기기 종류나 방향이 아니라 지금 쓸 수 있는 너비로 정해요.
/// 아이패드에서 창을 좁히면 아이폰과 같은 배치가 돼요.
///
/// | 크기 | 창 너비 | 예 |
/// |---|---|---|
/// | compact | 600 미만 | 아이폰, 아이패드의 좁은 창 |
/// | medium | 600 이상 840 미만 | 아이패드 세로 |
/// | expanded | 840 이상 | 아이패드 가로, 13인치 |
struct ScreenLayout: Equatable {
    enum Size { case compact, medium, expanded }
    /// 내용의 최대 너비. 글과 입력은 form, 여러 묶음을 보여주는 화면은 wide, 아래 버튼은 button이에요.
    enum Measure { case form, wide, button }

    var size = Size.compact
    var landscape = false
    var inSheet = false

    init() {}

    init(window: CGSize) {
        size = window.width < 600 ? .compact : window.width < 840 ? .medium : .expanded
        landscape = window.width > window.height
    }

    /// 시트는 창보다 좁아서 언제나 한 줄로 보여줘요.
    var sheet: ScreenLayout { var next = self; next.inSheet = true; return next }

    var isCompact: Bool { size == .compact }
    /// 내용을 두 묶음으로 나란히 놓을 수 있는지
    var twoPane: Bool { size == .expanded && !inSheet }
    /// 쉼이와 글을 나란히 놓을 수 있는지
    var sideBySide: Bool { twoPane && landscape }

    var margin: CGFloat { isCompact ? 16 : twoPane ? 32 : 24 }

    func maxWidth(_ measure: Measure) -> CGFloat {
        if isCompact { return 600 }
        return switch measure {
        case .form: 640 + margin * 2
        case .wide: (twoPane ? 1040 : 720) + margin * 2
        case .button: 480 + margin * 2
        }
    }

    /// 글자 크기. 아이패드는 더 멀리서 봐서 한 단계씩 키워요. 여기에 기기의 글자 크기 설정이 더해져요.
    func fontSize(_ pt: CGFloat) -> CGFloat {
        if isCompact { return pt }
        return switch pt {
        case 11: 12
        case 12: 13
        case 13: 14
        case 14: 16
        case 15: 17
        case 16: 18
        case 18: 20
        case 20: 22
        case 22: 26
        case 24: 28
        case 26: 32
        case 28: 32
        case 32: 40
        case 40: 48
        default: pt
        }
    }

    /// 버튼과 줄의 높이
    func control(_ height: CGFloat) -> CGFloat { isCompact ? height : height + 4 }
    /// 아이콘처럼 작은 그림
    func icon(_ side: CGFloat) -> CGFloat { isCompact ? side : (side * 1.2).rounded() }
    /// 화면 가운데의 큰 쉼이
    func mascot(_ side: CGFloat) -> CGFloat { isCompact ? side : (side * (sideBySide ? 1.5 : 1.3)).rounded() }
}

extension EnvironmentValues { @Entry var layout = ScreenLayout() }

private struct Readable: ViewModifier {
    var measure: ScreenLayout.Measure
    @Environment(\.layout) private var layout
    func body(content: Content) -> some View {
        content.frame(maxWidth: layout.maxWidth(measure)).frame(maxWidth: .infinity)
    }
}

private struct Typo: ViewModifier {
    var size: CGFloat
    var weight: Font.Weight
    @Environment(\.layout) private var layout
    func body(content: Content) -> some View { content.font(.pretendard(layout.fontSize(size), weight)) }
}

private struct PageMargin: ViewModifier {
    @Environment(\.layout) private var layout
    func body(content: Content) -> some View { content.padding(.horizontal, layout.margin) }
}

extension View {
    /// 넓은 화면에서 내용이 지나치게 퍼지지 않게 너비를 묶어 가운데에 둬요.
    func readable(_ measure: ScreenLayout.Measure = .form) -> some View { modifier(Readable(measure: measure)) }
    /// 아이폰 기준 글자 크기를 적으면 창 너비에 맞춰 커져요.
    func typo(_ size: CGFloat, _ weight: Font.Weight = .regular) -> some View { modifier(Typo(size: size, weight: weight)) }
    func pageMargin() -> some View { modifier(PageMargin()) }
}
