import SwiftUI
import UIKit

/// 멈칫 화면. 캔버스의 Entry, EmergencySheet, Typing, Wait, TimeSelect, Success, TimeUp을 한 화면에서 보여줘요.
struct InterventionView: View {
    private enum Step { case entry, emergency, task, time, success, goBack }
    /// 통과 후 쓸 시간 선택지(분). 기능 명세 1장.
    private static let passChoices = [5, 15, 30]
    private static let emergencyReasons = [("route", "길 찾기, 연락처 확인"), ("work", "일이나 공부 때문에"), ("just", "그냥 쓸래요")]

    let intervention: Intervention
    @Environment(Engine.self) private var engine
    @State private var step = Step.entry
    @State private var typed = ""
    @State private var reason: String?
    @Environment(\.layout) private var layout

    private var label: String { intervention.app.label }

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                VStack(spacing: 0) { content }
                    .multilineTextAlignment(.center)
                    .padding(24).frame(maxWidth: maxWidth).frame(maxWidth: .infinity, minHeight: geo.size.height)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .background { if showsMascot { Palette.skyGradient.ignoresSafeArea() } else { Color.white.ignoresSafeArea() } }
        .animation(.easeOut(duration: 0.2), value: step)
        .accessibilityAddTraits(.isModal)
    }

    private var showsMascot: Bool { [.entry, .success, .goBack].contains(step) }
    private var maxWidth: CGFloat { layout.isCompact ? 480 : layout.sideBySide && showsMascot ? 960 : 560 }

    /// 쉼이와 할 일. 가로로 넓은 화면에서는 나란히 놓아서 스크롤 없이 한눈에 보여요.
    @ViewBuilder private func stage(_ mood: Mascot.Mood, bubble: String? = nil, @ViewBuilder rest: () -> some View) -> some View {
        if layout.sideBySide {
            HStack(spacing: 48) {
                VStack(spacing: 14) {
                    if let bubble { UiBubble(bubble) }
                    Mascot(mood, 160)
                }
                .frame(maxWidth: .infinity)
                VStack(spacing: 0) { rest() }.frame(maxWidth: .infinity)
            }
        } else {
            if let bubble { UiBubble(bubble) }
            Mascot(mood, 160).padding(.top, bubble == nil ? 0 : 14).padding(.bottom, 16)
            rest()
        }
    }

    @ViewBuilder private var content: some View {
        switch step {
        case .entry: entry
        case .emergency: emergency
        case .task: task
        case .time: timeSelect
        case .success: success
        case .goBack: goBack
        }
    }

    // MARK: Entry, TimeUp

    @ViewBuilder private var entry: some View {
        let today = intervention.today
        let timeUp = intervention.timeUp
        let bubble = timeUp ? "약속한 시간이 다 됐어" : (today?.attempts ?? 0) > 1 ? "잠깐! 오늘 벌써 \(today!.attempts)번째야" : "잠깐!"
        stage(.stop, bubble: bubble) {
            Text(timeUp ? "여기까지 할까?" : "\(Josa.eulReul(label)) 열려고 해요").typo(24, .bold).accessibilityAddTraits(.isHeader)
            Text("잠시 숨 고르고, 정말 지금 열어야 하는지 생각해 봐요.").foregroundStyle(Palette.fgSecondary).padding(.top, 8)
            if let today, !timeUp {
                Text("오늘 참음 \(today.gaveUp)번, 열림 \(today.opened)번").typo(14).foregroundStyle(Palette.fgSecondary).padding(.top, 16)
            }
            UiButton(timeUp ? "여기까지 할게요" : "그만둘래요", variant: .brand, action: giveUp).padding(.top, 28)
            UiTextLink(timeUp ? "조금 더 쓰기" : "그래도 열기") { step = .task }
            if let today, today.emergencyPerDay > 0, !timeUp {
                if today.emergencyLeft > 0 {
                    UiTextLink("급한 일이면 바로 열기 (오늘 \(today.emergencyLeft)번 남음)") { step = .emergency }
                } else {
                    Text("오늘 급한 일 \(today.emergencyPerDay)번을 다 썼어요").typo(13).foregroundStyle(Palette.fgTertiary)
                }
            }
        }
    }

    @ViewBuilder private var emergency: some View {
        Text("급한 일로 바로 열까요?").typo(24, .bold)
        Text("문장 없이 바로 열려요. 오늘은 이번까지 \(intervention.today?.emergencyLeft ?? 0)번 쓸 수 있어요.")
            .foregroundStyle(Palette.fgSecondary).padding(.top, 8).padding(.bottom, 20)
        VStack(spacing: 8) {
            ForEach(Self.emergencyReasons, id: \.0) { key, text in
                UiSelectCard(text, on: reason == key) { reason = reason == key ? nil : key }
            }
        }
        Text("고른 이유는 기록에만 남아요.").typo(12).foregroundStyle(Palette.fgTertiary).padding(.vertical, 14)
        UiButton("바로 열기") { engine.emergency(reason: reason); reopen() }
        UiTextLink("멈칫 화면으로 돌아가기") { step = .entry }
    }

    // MARK: Typing, Wait

    @ViewBuilder private var task: some View {
        let task = intervention.task
        switch intervention.method {
        case .typing:
            Text("이 문장을 똑같이 따라 써요").typo(14).foregroundStyle(Palette.fgSecondary)
            // 기능 명세 4.3: 40자까지 22, 넘으면 18
            Text(task.sentence).typo(task.sentence.count <= 40 ? 22 : 18, .bold).lineSpacing(6).padding(.top, 12)
                .accessibilityIdentifier("typing-target")
            if !task.meanings.isEmpty {
                Text(task.meanings.joined(separator: " ")).typo(14).foregroundStyle(Palette.fgSecondary).padding(.top, 8)
            }
            if !task.sources.isEmpty {
                Text(task.sources.joined(separator: "\n")).typo(13).foregroundStyle(Palette.fgTertiary).padding(.top, 8)
            }
            CopyField(target: task.sentence, text: $typed).padding(.vertical, 20)
            UiButton("다 썼어요", action: afterTask).disabled(!Typing.isDone(task.sentence, typed))
            UiTextLink("그만둘래요", action: giveUp)
        case .meditation:
            Meditation(seconds: task.meditationSec, onDone: afterTask)
            UiTextLink("그만둘래요", action: giveUp)
        }
    }

    private func afterTask() {
        if let minutes = intervention.app.passMinutes { pass(minutes) } else { step = .time }
    }

    @ViewBuilder private var timeSelect: some View {
        Text("얼마나 쓸까요?").typo(24, .bold).padding(.bottom, 24)
        VStack(spacing: 8) {
            ForEach(Self.passChoices, id: \.self) { m in UiSelectCard("\(m)분", mode: .none) { pass(m) } }
        }
        UiTextLink("그만둘래요", action: giveUp).padding(.top, 8)
    }

    // MARK: Success

    @ViewBuilder private var success: some View {
        stage(.cheer) {
            Text("잘 참았어!").typo(26, .bold)
            Text("\(label) 대신 나랑 쉬어줘서 고마워").foregroundStyle(Palette.fgSecondary).padding(.top, 8)
            if let today = intervention.today {
                Text("오늘 \(today.gaveUp + 1)번 참았어요").typo(14, .bold).foregroundStyle(Palette.skyText).padding(.top, 16)
            }
            // iOS는 앱이 홈 화면으로 보내 줄 수 없어요.
            Text("이제 홈 화면으로 나가도 돼요").typo(13).foregroundStyle(Palette.fgTertiary).padding(.top, 24)
            UiButton("닫기", variant: .weak) { engine.leave() }.padding(.top, 12)
        }
    }

    /// 앱을 대신 열어 줄 수 없을 때
    @ViewBuilder private var goBack: some View {
        stage(.calm) {
            Text("이제 \(Josa.eulReul(label)) 열어도 돼요").typo(24, .bold)
            Text("홈 화면이나 앱 전환 화면에서 \(Josa.eulReul(label)) 다시 열어 주세요.").foregroundStyle(Palette.fgSecondary).padding(.top, 8)
            UiButton("닫기", variant: .weak) { engine.leave() }.padding(.top, 24)
        }
    }

    // MARK: 동작

    private func giveUp() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        engine.giveUp()
        step = .success
    }

    private func pass(_ minutes: Int) {
        engine.pass(minutes: minutes)
        reopen()
    }

    private func reopen() {
        if intervention.preview { return engine.leave() }
        guard let scheme = CatalogApp.find(intervention.app.id)?.scheme, let url = URL(string: "\(scheme)://") else { step = .goBack; return }
        UIApplication.shared.open(url) { opened in
            if opened { engine.leave() } else { step = .goBack }
        }
    }
}

private struct Meditation: View {
    var seconds: Int
    var onDone: () -> Void
    @State private var startedAt = Date()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TimelineView(.periodic(from: startedAt, by: 1)) { timeline in
            let left = max(0, seconds - Int(timeline.date.timeIntervalSince(startedAt).rounded()))
            VStack(spacing: 0) {
                Mascot(.breathe, 160)
                    .phaseAnimator([false, true]) { view, big in view.scaleEffect(big && !reduceMotion ? 1.08 : 1) } animation: { _ in .easeInOut(duration: 4) }
                Text("잠시 숨을 골라요").typo(24, .bold).padding(.top, 20)
                Text("\(left)초").typo(40).monospacedDigit().foregroundStyle(Palette.skyText).padding(.vertical, 14)
                UiButton(left == 0 ? "열기" : "명상이 끝나면 열 수 있어요", action: onDone).disabled(left > 0)
            }
        }
        .onAppear { startedAt = Date(); UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }
}
