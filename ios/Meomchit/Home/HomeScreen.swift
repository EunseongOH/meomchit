import SwiftUI

/// 홈. 캔버스의 Main, MainFirstDay, MainPermOff(단축어 연결 전), MainPaused 상태를 한 화면에서 보여줘요.
struct HomeScreen: View {
    private enum Route: Hashable { case add, setup, rule(String) }

    var onSettings: () -> Void
    @Environment(Engine.self) private var engine
    @State private var pausing = false
    @State private var strictPause: PauseOption?
    @State private var route: Route?
    @Environment(\.layout) private var layout

    var body: some View {
        let totals = HomeModel.totals(engine.today)
        let pause = engine.pause
        let waiting = engine.apps.count { !$0.isConnected }
        ScrollView {
            let isFirstDay = totals.attempts == 0 && pause == nil
            if layout.twoPane {
                HStack(alignment: .top, spacing: 40) {
                    header(totals: totals, pause: pause, waiting: waiting).frame(maxWidth: .infinity)
                    VStack(spacing: 16) {
                        appList.padding(.horizontal, 24).padding(.vertical, 12).background(.white, in: .rect(cornerRadius: 20))
                        if isFirstDay { firstTips(background: .white) }
                    }
                    .frame(maxWidth: .infinity)
                }
                .padding(.top, 24).padding(.bottom, 24).pageMargin().readable(.wide)
            } else {
                VStack(spacing: 0) {
                    header(totals: totals, pause: pause, waiting: waiting)
                        .padding(.top, 8).padding(.bottom, 20).pageMargin().readable(.wide).background(Palette.skyGradient)
                    VStack(spacing: 16) {
                        appList
                        if isFirstDay { firstTips(background: Palette.gray50) }
                    }
                    .padding(.top, 8).padding(.bottom, 24).pageMargin().readable(.wide).background(.white)
                }
            }
        }
        .background {
            if layout.twoPane { Palette.skyGradient.ignoresSafeArea() } else {
                VStack(spacing: 0) { Color(hex: 0xC6F2FF).frame(height: 300); Color.white }.ignoresSafeArea()
            }
        }
        .toolbar {
            ToolbarItem(placement: .topBarLeading) { Text("멈칫,").typo(20, .bold).fixedSize() }.sharedBackgroundVisibility(.hidden)
            ToolbarItem(placement: .topBarTrailing) {
                Button(pause == nil ? "잠시 쉬기" : "다시 켜기") { if pause == nil { pausing = true } else { engine.resume() } }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $route) { r in
            switch r {
            case .add: IOSAppPickScreen { route = engine.apps.contains { !$0.isConnected } ? .setup : nil }
            case .setup: IOSAppSetupScreen { route = nil }
            case .rule(let id): AppRuleScreen(id: id)
            }
        }
        .sheet(isPresented: $pausing) {
            PauseSheet(strict: engine.settings.strictMode) { option in
                if engine.settings.strictMode { strictPause = option } else { engine.pause(option) }
            }
        }
        .fullScreenCover(item: $strictPause) { option in
            TypeToConfirm(title: "\(option.label) 쉬기 전에 한 번 더", message: "엄격 모드라 문장을 따라 써야 쉴 수 있어요.",
                          target: option.strictSentence, confirmLabel: "\(option.label) 쉬기") { engine.pause(option) }
        }
    }

    private func header(totals: HomeModel.Totals, pause: Span?, waiting: Int) -> some View {
        VStack(spacing: 0) {
            if waiting > 0 {
                Button { route = .setup } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("앱 \(waiting)개가 아직 연결되지 않았어요").typo(16, .bold)
                            Text("단축어를 연결해야 쉼이가 나타나요").typo(13).foregroundStyle(Palette.fgSecondary)
                        }
                        Spacer()
                        Text("연결하기").typo(14, .bold).foregroundStyle(Palette.skyText)
                    }
                    .padding(16).background(.white, in: .rect(cornerRadius: 14)).contentShape(.rect)
                }
                .buttonStyle(.plain).padding(.bottom, 16)
            }
            Text(engine.refreshedAt.formatted(.dateTime.month().day().weekday(.wide).locale(Locale(identifier: "ko_KR")))).typo(14).foregroundStyle(Palette.fgSecondary)
            Text(pause != nil ? "쉬는 중이에요" : totals.attempts == 0 ? "오늘부터 시작" : "오늘 \(totals.attempts)번 열려고 했어요")
                .typo(24, .bold).padding(.top, 4).accessibilityAddTraits(.isHeader)
            Mascot(pause != nil ? .calm : .cheer, 140).padding(.vertical, 8)
            UiBubble(pause.map { "\($0.untilWall.formatted(.dateTime.hour().minute().locale(Locale(identifier: "ko_KR"))))에 다시 켜져. 푹 쉬어!" } ?? HomeModel.bubble(totals))
            HStack {
                stat("시도", totals.attempts)
                stat("참음", totals.gaveUp, highlight: true)
                stat("열림", totals.opened)
            }
            .padding(.vertical, 14).background(.white, in: .rect(cornerRadius: 16)).padding(.top, 16)
        }
    }

    private func stat(_ label: String, _ n: Int, highlight: Bool = false) -> some View {
        VStack(spacing: 2) {
            Text(label).typo(13).foregroundStyle(Palette.fgTertiary)
            Text("\(n)번").typo(20, .bold).foregroundStyle(highlight ? Palette.skyText : Palette.fg)
        }
        .frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }

    private var appList: some View {
        VStack(spacing: 0) {
            HStack {
                Text("제한 중인 앱").typo(18, .bold).accessibilityAddTraits(.isHeader)
                Spacer()
                Button { route = .add } label: { Text("+ 앱 추가").typo(14, .bold).foregroundStyle(Palette.skyText).frame(minHeight: 44).contentShape(.rect) }.buttonStyle(.plain)
            }
            ForEach(engine.apps) { app in
                let t = HomeModel.totals(engine.today.filter { $0.app == app.id })
                let left = engine.freeOpensLeft(app)
                Button { route = .rule(app.id) } label: {
                    HStack(spacing: 12) {
                        UiAppIcon(id: app.id, label: app.label)
                        UiListRow(title: app.label,
                                  detail: !app.isConnected ? "단축어 연결 전이에요" : app.rule == .nFree ? "그냥 열 수 있는 횟수 \(left)번 남았어요" : "열 때마다 멈칫, 오늘 \(t.gaveUp)번 참았어요",
                                  value: app.rule == .nFree ? "\(t.opened)/\(app.freeN)" : "\(t.opened)번")
                    }
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func firstTips(background: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("첫날 이렇게 해보세요").typo(14, .bold)
            ForEach(["평소처럼 써요. 멈칫 화면은 정한 횟수가 지나야 떠요", "밤에 기록 탭에서 오늘 몇 번 열었는지 봐요", "며칠 지나면 기록을 보며 규칙을 다듬어요"], id: \.self) {
                Text("• \($0)").typo(13).foregroundStyle(Palette.fgSecondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(16).background(background, in: .rect(cornerRadius: 14))
    }
}

private struct PauseSheet: View {
    var strict: Bool
    var onConfirm: (PauseOption) -> Void
    @State private var option = PauseOption.hour1
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        SheetBody {
            Text("멈칫을 쉬어갈까요?").typo(20, .bold)
            Text("쉬는 동안엔 제한한 앱이 그냥 열려요. 기록은 계속 남아요.").typo(14).foregroundStyle(Palette.fgSecondary)
            ForEach(PauseOption.allCases) { o in UiSelectCard(o.label, on: option == o) { option = o } }
            if strict { Text("엄격 모드라 쉬기 전에 문장을 한 번 따라 써요.").typo(13).foregroundStyle(Palette.fgTertiary) }
        } footer: {
            UiButton("\(option.label) 쉬기") { dismiss(); onConfirm(option) }
            UiButton("취소", variant: .ghost, large: false) { dismiss() }
        }
    }
}
