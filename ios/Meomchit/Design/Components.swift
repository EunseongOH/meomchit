import SwiftUI
import UIKit

// 캔버스의 Ui* 컴포넌트를 SwiftUI로 옮긴 것. 이름을 캔버스와 같게 둬요.

struct UiButton: View {
    enum Variant { case neutral, brand, weak, ghost, critical }
    var label: String
    var variant = Variant.neutral
    var large = true
    var action: () -> Void

    init(_ label: String, variant: Variant = .neutral, large: Bool = true, action: @escaping () -> Void) {
        self.label = label; self.variant = variant; self.large = large; self.action = action
    }

    var body: some View {
        Button(action: action) { Text(label).typo(large ? 16 : 14, .bold).frame(maxWidth: .infinity) }
            .buttonStyle(Style(variant: variant, height: large ? 52 : 40))
    }

    private struct Style: ButtonStyle {
        var variant: Variant
        var height: CGFloat
        @Environment(\.isEnabled) private var enabled
        @Environment(\.layout) private var layout

        func makeBody(configuration: Configuration) -> some View {
            let (bg, pressed, fg): (Color, Color, Color) = switch variant {
            case .neutral: (Palette.neutralCta, Palette.neutralCtaPressed, .white)
            case .brand: (Palette.sky, Palette.skyPressed, Palette.fg)
            case .weak: (Palette.gray100, Palette.weakPressed, Palette.fg)
            case .ghost: (.clear, Palette.gray100, Palette.fgSecondary)
            case .critical: (Palette.criticalWeakBg, Palette.criticalWeakPressed, Palette.criticalWeakFg)
            }
            configuration.label
                .padding(.horizontal, 12).frame(minHeight: layout.control(height))
                .foregroundStyle(enabled ? fg : Palette.disabledFg)
                .background(enabled ? (configuration.isPressed ? pressed : bg) : (variant == .ghost ? .clear : Palette.line), in: .rect(cornerRadius: 12))
                .contentShape(.rect)
                .contentShape(.hoverEffect, .rect(cornerRadius: 12))
                .hoverEffect(.highlight)
        }
    }
}

struct UiTextLink: View {
    var label: String
    var action: () -> Void
    init(_ label: String, action: @escaping () -> Void) { self.label = label; self.action = action }
    var body: some View {
        Button(action: action) { Text(label).typo(14).foregroundStyle(Palette.fgSecondary).frame(maxWidth: .infinity, minHeight: 44).contentShape(.rect) }
            .buttonStyle(.plain)
    }
}

struct UiPageHeading: View {
    var title: String
    var sub: String?
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).typo(24, .bold).lineSpacing(4).accessibilityAddTraits(.isHeader)
            if let sub { Text(sub).typo(14).lineSpacing(4).foregroundStyle(Palette.fgSecondary) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 8)
    }
}

struct UiCheckbox: View {
    var on: Bool
    var round = false
    @Environment(\.layout) private var layout
    var body: some View {
        let side = layout.icon(22)
        RoundedRectangle(cornerRadius: round ? side / 2 : 6)
            .fill(on ? Palette.control : .clear)
            .strokeBorder(on ? Palette.control : Palette.disabled, lineWidth: 2)
            .frame(width: side, height: side)
            .overlay { if on { Image(systemName: "checkmark").font(.system(size: layout.icon(11), weight: .bold)).foregroundStyle(.white) } }
            .accessibilityHidden(true)
    }
}

struct UiSelectCard<Leading: View>: View {
    enum Mode { case radio, check, none }
    var title: String
    var detail: String?
    var meta: String?
    var on = false
    var mode = Mode.radio
    @ViewBuilder var leading: Leading
    var action: () -> Void
    @Environment(\.isEnabled) private var enabled

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                leading
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).typo(16, .bold).foregroundStyle(enabled ? Palette.fg : Palette.fgTertiary)
                    if let detail { Text(detail).typo(13).foregroundStyle(Palette.fgTertiary) }
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                if let meta { Text(meta).typo(13).foregroundStyle(Palette.fgTertiary) }
                if mode != .none { UiCheckbox(on: on, round: mode == .radio) }
            }
            .padding(.horizontal, 16).padding(.vertical, 14)
            .background(on ? Palette.selectedBg : .white, in: .rect(cornerRadius: 12))
            .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(on ? Palette.sky.opacity(0.4) : Palette.line) }
            .contentShape(.rect)
            .contentShape(.hoverEffect, .rect(cornerRadius: 12))
            .hoverEffect(.highlight)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

extension UiSelectCard where Leading == EmptyView {
    init(_ title: String, detail: String? = nil, meta: String? = nil, on: Bool = false, mode: Mode = .radio, action: @escaping () -> Void) {
        self.init(title: title, detail: detail, meta: meta, on: on, mode: mode, leading: { EmptyView() }, action: action)
    }
}

struct UiStepper: View {
    var label: String
    @Binding var value: Int
    var range: ClosedRange<Int>
    var body: some View {
        HStack {
            Text(label).typo(14)
            Spacer()
            step("minus", "줄이기", -1)
            Text("\(value)").typo(18, .bold).monospacedDigit().frame(minWidth: 32)
            step("plus", "늘리기", 1)
        }
        .padding(.leading, 16).padding(.trailing, 8).padding(.vertical, 6)
        .background(Palette.gray50, in: .rect(cornerRadius: 12))
    }
    private func step(_ icon: String, _ name: String, _ by: Int) -> some View {
        Button { value += by } label: { Image(systemName: icon).frame(width: 44, height: 44).contentShape(.rect) }
            .buttonStyle(.plain).disabled(!range.contains(value + by)).foregroundStyle(range.contains(value + by) ? Palette.fg : Palette.disabled)
            .accessibilityLabel("\(label) \(name)")
    }
}

struct UiCallout: View {
    var title: String?
    var text: String
    var brand = false
    var icon = "info.circle"
    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: icon).foregroundStyle(brand ? Palette.skyText : Palette.fgSecondary).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                if let title { Text(title).typo(14, .bold) }
                Text(text).typo(13).lineSpacing(3).foregroundStyle(Palette.fgSecondary)
            }
            Spacer(minLength: 0)
        }
        .padding(14)
        .background(brand ? Palette.selectedBg : Palette.gray50, in: .rect(cornerRadius: 12))
    }
}

struct UiBubble: View {
    var text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).typo(14).multilineTextAlignment(.center)
            .padding(.horizontal, 16).padding(.vertical, 10)
            .background(.white, in: .rect(cornerRadius: 16))
            .shadow(color: .black.opacity(0.05), radius: 6, y: 2)
    }
}

/// 쉼이
struct Mascot: View {
    enum Mood: String { case calm, stop, breathe, worried, cheer, cheer2 }
    var mood: Mood
    var size: CGFloat
    @Environment(\.layout) private var layout
    init(_ mood: Mood, _ size: CGFloat) { self.mood = mood; self.size = size }

    var body: some View {
        let side = size >= 100 ? layout.mascot(size) : layout.icon(size)
        Group {
            if let path = Bundle.main.path(forResource: "shimi_\(mood.rawValue)", ofType: "webp"), let image = UIImage(contentsOfFile: path) {
                Image(uiImage: image).resizable().scaledToFit()
            } else { Color.clear }
        }
        .frame(width: side, height: side)
        .accessibilityHidden(true)
    }
}

/// iOS는 다른 앱의 아이콘을 주지 않아서 첫 글자를 보여줘요.
struct UiAppIcon: View {
    var id: String
    var label: String
    var size: CGFloat = 40
    @Environment(\.layout) private var layout
    var body: some View {
        let side = layout.icon(size)
        Text(label.prefix(1)).font(.system(size: side * 0.42, weight: .bold)).foregroundStyle(.white)
            .frame(width: side, height: side)
            .background(Color(hex: CatalogApp.find(id)?.color ?? 0x6B717C), in: .rect(cornerRadius: side * 0.27))
            .accessibilityHidden(true)
    }
}

struct UiListRow: View {
    var title: String
    var detail: String?
    var value: String?
    var chevron = true
    @Environment(\.layout) private var layout
    var body: some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).typo(16, .medium)
                if let detail { Text(detail).typo(13).foregroundStyle(Palette.fgTertiary) }
            }
            .multilineTextAlignment(.leading)
            Spacer(minLength: 8)
            if let value { Text(value).typo(14).foregroundStyle(Palette.fgSecondary).multilineTextAlignment(.trailing) }
            if chevron { Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.fgTertiary).accessibilityHidden(true) }
        }
        .frame(minHeight: layout.isCompact ? 56 : 64).contentShape(.rect)
    }
}

struct UiSwitchRow: View {
    var title: String
    var detail: String?
    @Binding var on: Bool
    @Environment(\.layout) private var layout
    var body: some View {
        Toggle(isOn: $on) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).typo(16, .medium)
                if let detail { Text(detail).typo(13).foregroundStyle(Palette.fgTertiary) }
            }
        }
        .tint(Palette.control).frame(minHeight: layout.isCompact ? 56 : 64)
    }
}

struct UiSectionLabel: View {
    var text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).typo(14, .bold).foregroundStyle(Palette.fgTertiary).frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 8).padding(.bottom, 4).accessibilityAddTraits(.isHeader)
    }
}

/// 구역 사이 구분선. 아이폰은 화면 끝까지 닿는 띠, 넓은 화면은 내용 너비의 가는 선이에요.
struct UiSectionDivider: View {
    @Environment(\.layout) private var layout
    var body: some View {
        if layout.isCompact {
            Palette.gray50.frame(height: 8).padding(.vertical, 12).padding(.horizontal, -layout.margin)
        } else {
            Palette.line.frame(height: 1).padding(.vertical, 20)
        }
    }
}

/// 하나를 고르는 아래 시트(OptPassTime, OptReentry, OptMeditation, OptEmergency, OptDayStart)
struct UiOptionSheet<Value: Hashable>: View {
    struct Option { var value: Value; var label: String; var detail: String? }
    var title: String
    var description: String
    var options: [Option]
    @State var picked: Value
    var onSave: (Value) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody {
            Text(title).typo(20, .bold)
            Text(description).typo(14).foregroundStyle(Palette.fgSecondary)
            ForEach(options, id: \.value) { o in UiSelectCard(o.label, detail: o.detail, on: picked == o.value) { picked = o.value } }
        } footer: {
            UiButton("저장") { onSave(picked); dismiss() }
        }
    }
}

/// 멈칫의 아래 시트. 내용이 길면 내용만 스크롤되고 버튼은 아래에 붙어 있어요.
struct SheetBody<Content: View, Footer: View>: View {
    @ViewBuilder var content: Content
    @ViewBuilder var footer: Footer
    @State private var height: CGFloat = 400
    @Environment(\.layout) private var layout

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, layout.sheet.margin).padding(.top, 28).padding(.bottom, 8)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaInset(edge: .bottom) { VStack(spacing: 4) { footer }.padding(.horizontal, layout.sheet.margin).padding(.vertical, 16).background(.white) }
        .foregroundStyle(Palette.fg)
        .background(.white)
        .environment(\.layout, layout.sheet)
        .presentationDetents([.height(height + (layout.isCompact ? 130 : 140)), .large])
        .presentationDragIndicator(.visible)
        .presentationBackground(.white)
    }
}

/// 위는 스크롤되고 아래에 버튼이 붙어 있는 화면.
/// 넓은 화면에서는 제목을 왼쪽에, 고르는 내용과 버튼을 오른쪽에 놓아요.
struct PageBody<Content: View, Footer: View>: View {
    var heading: UiPageHeading?
    var measure = ScreenLayout.Measure.form
    @ViewBuilder var content: Content
    @ViewBuilder var footer: Footer
    @Environment(\.layout) private var layout

    var body: some View {
        Group {
            if layout.twoPane, let heading {
                HStack(alignment: .top, spacing: 24) {
                    heading.padding(.leading, layout.margin).padding(.top, 24).frame(maxWidth: 400)
                    pane(.form)
                }
                .readable(.wide)
            } else {
                pane(measure)
            }
        }
        .background(.white)
    }

    private func pane(_ measure: ScreenLayout.Measure) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if let heading, !layout.twoPane { heading.padding(.bottom, 8) }
                content
            }
            .padding(.top, layout.isCompact || layout.inSheet ? 0 : 24).padding(.bottom, 16)
            .pageMargin().readable(measure)
        }
        .scrollDismissesKeyboard(.interactively)
        .safeAreaInset(edge: .bottom) {
            VStack(spacing: 4) { footer }.padding(.vertical, 12).pageMargin().readable(.button).background(.white)
        }
    }
}

/// 넓은 화면에서는 두 묶음을 나란히, 좁은 화면에서는 위아래로 놓아요.
struct TwoPane<Leading: View, Trailing: View>: View {
    var spacing: CGFloat = 0
    @ViewBuilder var leading: Leading
    @ViewBuilder var trailing: Trailing
    @Environment(\.layout) private var layout

    var body: some View {
        if layout.twoPane {
            HStack(alignment: .top, spacing: 48) {
                VStack(alignment: .leading, spacing: 0) { leading }.frame(maxWidth: .infinity, alignment: .leading)
                VStack(alignment: .leading, spacing: 0) { trailing }.frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            VStack(alignment: .leading, spacing: spacing) {
                VStack(alignment: .leading, spacing: 0) { leading }
                VStack(alignment: .leading, spacing: 0) { trailing }
            }
        }
    }
}
