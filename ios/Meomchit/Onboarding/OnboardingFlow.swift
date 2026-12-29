import SwiftUI
import UserNotifications

/// 처음 설정. 화면 이름은 docs/screens.md와 같아요.
struct OnboardingFlow: View {
    enum Page: Hashable { case intro, goal, iosHowItWorks, iosAppPick, iosAppSetup, ruleFirst, methodPick, preview, done }

    /// 고른 앱 모두에 똑같이 넣을 규칙
    struct Draft {
        var rule = RestrictedApp.Rule.nFree
        var freeN = 3
        var typing = true
        var meditation = false
        var escalate = true
        var method: RestrictedApp.MethodChoice { typing && meditation ? .both : meditation ? .meditation : .typing }
    }

    @Environment(Engine.self) private var engine
    @State private var path: [Page] = []
    @State private var draft = Draft()

    var body: some View {
        NavigationStack(path: $path) {
            SplashScreen { path.append(.intro) }
                .navigationDestination(for: Page.self) { page in
                    switch page {
                    case .intro: IntroScreen { path.append(.goal) }
                    case .goal: GoalScreen { path.append(.iosHowItWorks) }
                    case .iosHowItWorks: IOSHowItWorksScreen { path.append(.iosAppPick) }
                    case .iosAppPick: IOSAppPickScreen(step: "3/5") { path.append(.iosAppSetup) }
                    case .iosAppSetup: IOSAppSetupScreen(step: "3/5") { path.append(.ruleFirst) }
                    case .ruleFirst: RuleFirstScreen(draft: $draft) { path.append(.methodPick) }
                    case .methodPick: MethodPickScreen(draft: $draft) { saveRules(); path.append(.preview) }
                    case .preview: PreviewScreen(draft: draft) { path.append(.done) }
                    case .done: DoneScreen(draft: draft) { engine.update { $0.settings.onboardingDone = true } }
                    }
                }
        }
    }

    private func saveRules() {
        engine.update { s in
            for i in s.apps.indices {
                s.apps[i].rule = draft.rule
                s.apps[i].freeN = draft.freeN
                s.apps[i].method = draft.method
                s.apps[i].escalate = draft.escalate
            }
        }
    }
}

private struct StepLabel: ViewModifier {
    var step: String?
    func body(content: Content) -> some View {
        content.navigationBarTitleDisplayMode(.inline).toolbar {
            if let step { ToolbarItem(placement: .principal) { Text(step).typo(13).foregroundStyle(Palette.fgTertiary).accessibilityLabel("\(step) 단계") } }
        }
    }
}

extension View { func stepLabel(_ step: String?) -> some View { modifier(StepLabel(step: step)) } }

private struct SplashScreen: View {
    var onStart: () -> Void
    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            Mascot(.calm, 160)
            Text("멈칫,").typo(32, .bold).padding(.top, 16)
            Text("열기 전에, 한 박자").foregroundStyle(Palette.fgSecondary)
            Spacer()
            UiButton("시작하기", action: onStart).padding(.vertical, 16).pageMargin().readable(.button)
        }
        .frame(maxWidth: .infinity).background(Palette.skyGradient.ignoresSafeArea())
    }
}

private struct IntroScreen: View {
    var onDone: () -> Void
    @State private var page = 0
    private let pages: [(Mascot.Mood, String, String, String)] = [
        (.calm, "안녕, 나는 쉼이야", "열기 전에, 멈칫", "습관처럼 여는 앱 앞에서\n내가 대신 한 박자 쉬어줄게"),
        (.breathe, "혼내는 건 내 일이 아니야", "막지 않고, 같이 쉬어가요", "문장을 따라 쓰거나\n쉼이와 1분 명상하며 한 박자 쉬어요"),
        (.cheer, "오늘 몇 번 열었는지도 알려줄게", "몇 번까지는 괜찮아요", "정한 횟수까지는 그냥 열리고\n그다음부터 내가 나타나요"),
    ]
    var body: some View {
        VStack(spacing: 0) {
            TabView(selection: $page) {
                ForEach(pages.indices, id: \.self) { i in
                    let p = pages[i]
                    VStack(spacing: 0) {
                        UiBubble(p.1)
                        Mascot(p.0, 180).padding(.vertical, 16)
                        Text(p.2).typo(24, .bold)
                        Text(p.3).lineSpacing(5).foregroundStyle(Palette.fgSecondary).padding(.top, 10)
                    }
                    .multilineTextAlignment(.center).padding(24).tag(i)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            UiButton(page == pages.count - 1 ? "시작하기" : "다음") {
                if page == pages.count - 1 { onDone() } else { withAnimation { page += 1 } }
            }
            .padding(.vertical, 16).pageMargin().readable(.button)
        }
        .background(Palette.skyGradient.ignoresSafeArea())
        .stepLabel("\(page + 1) / \(pages.count)")
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("건너뛰기", action: onDone) } }
    }
}

private struct GoalScreen: View {
    var onNext: () -> Void
    @Environment(Engine.self) private var engine
    private let goals = [("sleep", "잠들기 전"), ("work", "공부와 업무"), ("morning", "아침 시간"), ("people", "가족, 친구와의 시간"), ("less", "그냥 덜 쓰고 싶어요")]
    var body: some View {
        PageBody(heading: UiPageHeading(title: "어떤 시간을\n되찾고 싶나요?", sub: "여러 개 골라도 되고, 건너뛰어도 괜찮아요")) {
            VStack(spacing: 8) {
                ForEach(goals, id: \.0) { key, label in
                    UiSelectCard(label, on: engine.settings.goals.contains(key), mode: .check) {
                        engine.update { $0.settings.goals.formSymmetricDifference([key]) }
                    }
                }
            }
        } footer: { UiButton("다음", action: onNext) }
        .stepLabel("1/5")
    }
}

/// IOSHowItWorks: 단축어 방식 안내
private struct IOSHowItWorksScreen: View {
    var onNext: () -> Void
    @State private var notification = UNAuthorizationStatus.notDetermined
    @Environment(\.layout) private var layout

    var body: some View {
        let side = layout.icon(44)
        PageBody(heading: UiPageHeading(title: "\(deviceName)에서는 단축어로\n쉼이를 불러요", sub: "앱을 열면 단축어가 멈칫을 대신 열어줘요. 한 번만 연결해 두면 돼요.")) {
            HStack(alignment: .top) {
                flow("앱을 열면") { UiAppIcon(id: "instagram", label: "인", size: 44) }
                Image(systemName: "arrow.right").foregroundStyle(Palette.fgTertiary).padding(.top, 14)
                flow("단축어가\n멈칫을 부르고") {
                    Image(systemName: "square.2.layers.3d").font(.system(size: layout.icon(20), weight: .semibold)).foregroundStyle(.white)
                        .frame(width: side, height: side).background(Palette.neutralCta, in: .rect(cornerRadius: 11))
                }
                Image(systemName: "arrow.right").foregroundStyle(Palette.fgTertiary).padding(.top, 14)
                flow("쉼이가\n인사해요") { Mascot(.calm, 56).frame(width: side, height: side) }
            }
            .padding(.horizontal, 12).padding(.vertical, 20).background(Palette.gray50, in: .rect(cornerRadius: 16)).padding(.vertical, 20)
            .accessibilityElement(children: .combine)

            UiSectionLabel("필수")
            UiListRow(title: "단축어 앱", detail: "Apple 기본 앱이에요. 지웠다면 App Store에서 다시 받아 주세요", chevron: false)
            UiSectionLabel("선택")
            Button {
                Task { _ = await Notifier.shared.requestPermission(); notification = await Notifier.shared.status() }
            } label: {
                UiListRow(title: "알림", detail: "남은 횟수와 약속한 시간이 끝난 것을 알려드려요",
                          value: notification == .authorized ? "허용됨" : notification == .denied ? "꺼짐" : "허용하기", chevron: false)
            }
            .buttonStyle(.plain).disabled(notification != .notDetermined)
        } footer: { UiButton("다음", action: onNext) }
        .stepLabel("2/5")
        .task { notification = await Notifier.shared.status() }
    }

    private func flow(_ text: String, @ViewBuilder icon: () -> some View) -> some View {
        VStack(spacing: 8) { icon(); Text(text).typo(13).multilineTextAlignment(.center) }.frame(maxWidth: .infinity)
    }
}

@MainActor var deviceName: String { UIDevice.current.userInterfaceIdiom == .pad ? "아이패드" : "아이폰" }

private struct RuleFirstScreen: View {
    @Binding var draft: OnboardingFlow.Draft
    var onNext: () -> Void
    @Environment(Engine.self) private var engine
    var body: some View {
        PageBody(heading: UiPageHeading(title: "언제부터\n멈칫할까요?", sub: "고른 앱 \(engine.apps.count)개에 같은 규칙이 적용돼요. 나중에 앱마다 바꿀 수 있어요")) {
            VStack(alignment: .leading, spacing: 8) {
                UiSelectCard("열 때마다", detail: "바로 멈칫 화면이 떠요", on: draft.rule == .every) { draft.rule = .every }
                UiSelectCard("정한 횟수가 지나면", detail: "그 전까지는 멈칫 없이 그냥 열려요", on: draft.rule == .nFree) { draft.rule = .nFree }
                if draft.rule == .nFree {
                    UiStepper(label: "하루에 그냥 열 횟수", value: $draft.freeN, range: RuleOptions.freeRange)
                }
                UiCallout(text: "처음엔 넉넉하게 시작하고, 기록을 보며 줄여가는 사람이 오래 써요.", brand: true)
            }
        } footer: { UiButton("다음", action: onNext) }
        .stepLabel("4/5")
    }
}

private struct MethodPickScreen: View {
    @Binding var draft: OnboardingFlow.Draft
    var onNext: () -> Void
    var body: some View {
        PageBody(heading: UiPageHeading(title: "멈칫 화면에서\n무엇을 할까요?", sub: "둘 다 고르면 번갈아 나와서 덜 지루해요")) {
            VStack(spacing: 8) {
                // 둘 중 하나는 꼭 남아 있어야 해요.
                UiSelectCard("문장 따라 쓰기", detail: "내 문장이나 모음의 문장을 똑같이 입력해요", meta: "약 20초", on: draft.typing, mode: .check) {
                    if draft.meditation || !draft.typing { draft.typing.toggle() }
                }
                UiSelectCard("1분 명상", detail: "쉼이와 함께 눈을 감고 숨에 집중해요", meta: "1분", on: draft.meditation, mode: .check) {
                    if draft.typing || !draft.meditation { draft.meditation.toggle() }
                }
                UiSwitchRow(title: "많이 열수록 조금씩 길게", detail: "같은 날 여러 번 열면 문장과 명상이 길어져요", on: $draft.escalate)
            }
        } footer: { UiButton("다음", action: onNext) }
        .stepLabel("5/5")
    }
}

private struct PreviewScreen: View {
    var draft: OnboardingFlow.Draft
    var onNext: () -> Void
    @Environment(Engine.self) private var engine
    private var label: String { engine.apps.first?.label ?? "인스타그램" }
    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            UiBubble("\(Josa.eulReul(label)) 열면 내가 이렇게 나타나")
            Mascot(.stop, 180).padding(.vertical, 14)
            Text("실제 앱을 열지 않고 한 번 해볼 수 있어요").typo(14).foregroundStyle(Palette.fgSecondary)
            Spacer()
            UiButton("직접 해보기") { engine.startPreview(label: label, method: draft.typing ? .typing : .meditation); onNext() }.padding(.vertical, 16).pageMargin().readable(.button)
        }
        .frame(maxWidth: .infinity).background(Palette.skyGradient.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("건너뛰기", action: onNext) } }
    }
}

private struct DoneScreen: View {
    var draft: OnboardingFlow.Draft
    var onStart: () -> Void
    @Environment(Engine.self) private var engine
    private var waiting: Int { engine.apps.count { !$0.isConnected } }
    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                Mascot(.cheer2, 160).padding(.top, 24)
                Text("준비 끝!").typo(26, .bold).padding(.top, 16)
                Text(waiting == 0 ? "이제 이 앱들을 열면\n내가 먼저 인사할게" : "단축어를 연결한 앱부터\n내가 먼저 인사할게")
                    .foregroundStyle(Palette.fgSecondary).multilineTextAlignment(.center).padding(.top, 8).padding(.bottom, 20)
                VStack(spacing: 6) {
                    ForEach(engine.apps) { app in
                        HStack(spacing: 12) {
                            UiAppIcon(id: app.id, label: app.label)
                            UiListRow(title: app.label, detail: draft.rule == .every ? "열 때마다" : "\(draft.freeN)번까지는 그냥 열려요",
                                      value: app.isConnected ? nil : "연결 전", chevron: false)
                        }
                        .padding(.horizontal, 16).background(.white, in: .rect(cornerRadius: 12))
                    }
                }
            }
            .padding(.vertical, 16).pageMargin().readable()
        }
        .safeAreaInset(edge: .bottom) { UiButton("시작하기", action: onStart).padding(.vertical, 16).pageMargin().readable(.button) }
        .background(Palette.skyGradient.ignoresSafeArea())
        .navigationBarBackButtonHidden()
    }
}
