import SwiftUI
import UIKit

/// 문장을 따라 쓰는 칸. 붙여넣기, 끌어 놓기, 자동 완성은 받지 않아요.
struct CopyTextView: UIViewRepresentable {
    @Binding var text: String

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> UITextView {
        let view = NoPasteTextView()
        view.delegate = context.coordinator
        view.font = UIFontMetrics(forTextStyle: .body).scaledFont(for: UIFont(name: "Pretendard-Regular", size: 18) ?? .systemFont(ofSize: 18))
        view.adjustsFontForContentSizeCategory = true
        view.autocorrectionType = .no
        view.spellCheckingType = .no
        view.inlinePredictionType = .no
        view.autocapitalizationType = .none
        view.smartQuotesType = .no
        view.smartDashesType = .no
        view.textDragInteraction?.isEnabled = false
        view.backgroundColor = .clear
        view.isScrollEnabled = false
        view.textContainerInset = UIEdgeInsets(top: 14, left: 10, bottom: 14, right: 10)
        view.accessibilityLabel = "문장 입력"
        view.accessibilityIdentifier = "typing-field"
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        DispatchQueue.main.async { view.becomeFirstResponder() }
        return view
    }

    func updateUIView(_ view: UITextView, context: Context) {
        context.coordinator.parent = self
        // 한글을 조합하는 중에 글자를 다시 넣으면 조합이 깨져요. 다를 때만 넣어요.
        if view.text != text && view.markedTextRange == nil { view.text = text }
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UITextView, context: Context) -> CGSize? {
        let width = proposal.width ?? 300
        return CGSize(width: width, height: max(96, uiView.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude)).height))
    }

    final class Coordinator: NSObject, UITextViewDelegate {
        var parent: CopyTextView
        init(_ parent: CopyTextView) { self.parent = parent }

        func textView(_ view: UITextView, shouldChangeTextIn range: NSRange, replacementText: String) -> Bool {
            if replacementText == "\n" { return false }
            let old = view.text as NSString
            return Typing.acceptChange(view.text, old.replacingCharacters(in: range, with: replacementText))
        }
        func textViewDidChange(_ view: UITextView) { parent.text = view.text }
    }

    private final class NoPasteTextView: UITextView {
        override func canPerformAction(_ action: Selector, withSender sender: Any?) -> Bool {
            action == #selector(paste(_:)) ? false : super.canPerformAction(action, withSender: sender)
        }
        override func paste(_ sender: Any?) {}
    }
}

/// 따라 쓰는 칸과 진행 표시
struct CopyField: View {
    var target: String
    @Binding var text: String

    var body: some View {
        let mistake = Typing.hasMistake(target, text)
        VStack(spacing: 6) {
            CopyTextView(text: $text)
                .background(.white, in: .rect(cornerRadius: 12))
                .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(mistake ? Palette.critical : Palette.control, lineWidth: 1.5) }
            HStack {
                Text(mistake ? "다른 글자가 있어요. 문장을 다시 봐 주세요" : "붙여넣기는 할 수 없어요")
                    .foregroundStyle(mistake ? Palette.criticalWeakFg : Palette.fgTertiary)
                Spacer()
                Text("\(Typing.matchedPrefix(target, text)) / \(Typing.length(target))").monospacedDigit().foregroundStyle(Palette.fgSecondary)
            }
            .font(.pretendard(13))
        }
    }
}

/// 문장을 똑같이 따라 써야 다음으로 가는 화면(LoosenConfirm, StrictPause, 엄격 모드 끄기)
struct TypeToConfirm: View {
    var title: String
    var message: String
    var target: String
    var confirmLabel: String
    var critical = false
    var onConfirm: () -> Void
    @State private var typed = ""
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            PageBody {
                UiPageHeading(title: title, sub: message)
                Text(target).font(.pretendard(18, .bold)).lineSpacing(6).padding(.vertical, 16)
                CopyField(target: target, text: $typed)
            } footer: {
                UiButton(confirmLabel, variant: critical ? .critical : .neutral) { dismiss(); onConfirm() }.disabled(!Typing.isDone(target, typed))
            }
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } } }
        }
        .foregroundStyle(Palette.fg)
    }
}
