import SwiftUI

/// IOSAppPick, AppAdd: 제한할 앱 고르기. 고르는 즉시 저장해서 단축어의 앱 목록에 바로 나와요.
struct IOSAppPickScreen: View {
    var step: String?
    var onNext: () -> Void
    @Environment(Engine.self) private var engine
    @State private var query = ""
    @State private var removing: RestrictedApp?
    @FocusState private var searching: Bool
    @Environment(\.layout) private var layout

    private var limit: Int? { engine.gate.limit(.restrictedApps) }
    private var canAdd: Bool { engine.gate.allows(.restrictedApps, current: engine.apps.count) }
    private var name: String { query.trimmingCharacters(in: .whitespaces) }

    private var shown: [CatalogApp] {
        let custom = engine.apps.filter { CatalogApp.find($0.id) == nil }.map { CatalogApp(id: $0.id, label: $0.label, scheme: nil, color: 0x6B717C) }
        return (custom + CatalogApp.all).filter { name.isEmpty || $0.label.localizedCaseInsensitiveContains(name) || $0.id.localizedCaseInsensitiveContains(name) }
    }

    var body: some View {
        PageBody(heading: UiPageHeading(title: "어떤 앱을 열 때\n멈칫할까요?", sub: limit.map { "지금은 \($0)개까지 고를 수 있어요" })) {
            HStack {
                Image(systemName: "magnifyingglass").foregroundStyle(Palette.fgTertiary)
                TextField("앱 이름으로 검색", text: $query).focused($searching).autocorrectionDisabled().submitLabel(.done)
            }
            .padding(.horizontal, 14).frame(minHeight: 48).background(Palette.gray100, in: .rect(cornerRadius: 12)).padding(.vertical, 12)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: layout.isCompact ? 1 : 2), spacing: layout.isCompact ? 6 : 8) {
                ForEach(shown) { app in row(app) }
            }
            VStack(spacing: 6) {
                if !name.isEmpty && !shown.contains(where: { $0.label == name }) {
                    UiSelectCard("'\(name)' 추가하기", detail: "목록에 없는 앱도 이름을 적어 넣을 수 있어요", mode: .none) { add(.custom(name)); query = "" }.disabled(!canAdd)
                }
            }
        } footer: {
            UiButton(engine.apps.isEmpty ? "앱을 골라주세요" : "\(engine.apps.count)개 선택 완료", action: onNext).disabled(engine.apps.isEmpty)
        }
        .stepLabel(step)
        .fullScreenCover(item: $removing) { app in LoosenConfirmScreen(app: app) { engine.removeApp(app.id) } }
    }

    private func row(_ app: CatalogApp) -> some View {
        let current = engine.app(app.id)
        return UiSelectCard(title: app.label, on: current != nil, mode: .check, leading: { UiAppIcon(id: app.id, label: app.label) }) {
            searching = false
            if let current {
                // 처음 설정할 때는 자유롭게 바꾸고, 그 뒤에는 문장을 따라 써야 뺄 수 있어요.
                if engine.settings.onboardingDone { removing = current } else { engine.removeApp(app.id) }
            } else { add(app) }
        }
        .disabled(current == nil && !canAdd)
    }

    private func add(_ app: CatalogApp) {
        guard canAdd, engine.app(app.id) == nil else { return }
        engine.update { $0.apps.append(RestrictedApp(id: app.id, label: app.label)) }
    }
}

/// IOSAppSetup, IOSTestOpen: 앱마다 단축어를 연결하고, 한 번 열어서 확인해요.
struct IOSAppSetupScreen: View {
    var step: String?
    var onNext: () -> Void
    @Environment(Engine.self) private var engine
    @State private var guide: RestrictedApp?
    @Environment(\.layout) private var layout

    var body: some View {
        let apps = engine.apps
        let connected = apps.count { $0.isConnected }
        PageBody(heading: UiPageHeading(title: "앱마다 단축어를\n하나씩 연결해요", sub: "단축어를 만든 뒤 그 앱을 한 번 열었다가 돌아오면 연결됨으로 바뀌어요.")) {
            HStack {
                Text("연결한 앱").typo(14, .bold)
                Spacer()
                Text("\(connected) / \(apps.count)").typo(14, .bold).foregroundStyle(Palette.skyText)
            }
            .padding(.top, 16)
            ProgressView(value: Double(connected), total: Double(max(apps.count, 1))).tint(Palette.sky).padding(.vertical, 8)
            ForEach(apps) { app in
                HStack(spacing: 12) {
                    UiAppIcon(id: app.id, label: app.label)
                    Text(app.label).typo(16, .medium)
                    Spacer()
                    if app.isConnected {
                        Label("연결됨", systemImage: "checkmark").typo(13, .bold).foregroundStyle(Palette.skyText)
                    } else {
                        UiButton("연결하기", large: false) { guide = app }.frame(width: layout.isCompact ? 100 : 120).accessibilityLabel("\(app.label) 연결하기")
                    }
                }
                .frame(minHeight: 64)
            }
            UiCallout(text: "앱마다 한 번씩만 하면 돼요. 앱을 더 추가할 때도 같은 방법이에요.").padding(.top, 12)
        } footer: {
            if connected == apps.count { UiButton("다음", action: onNext) } else {
                UiButton("\(apps.count - connected)개 남았어요") {}.disabled(true)
                UiTextLink("나중에 연결할게요", action: onNext)
            }
        }
        .stepLabel(step)
        .sheet(item: $guide) { IOSManualGuideScreen(app: $0) }
    }
}

/// IOSManualGuide: 단축어 앱에서 직접 만드는 순서. iOS 27에서 자동화 탭이 없어져서 순서가 달라요.
struct IOSManualGuideScreen: View {
    var app: RestrictedApp
    @Environment(\.openURL) private var openURL
    @Environment(\.dismiss) private var dismiss
    @Environment(Engine.self) private var engine
    @Environment(\.layout) private var layout

    private struct Step { var text: LocalizedStringKey; var note: String? }

    private var steps: [Step] {
        let name = app.label
        var list: [Step] = []
        if #available(iOS 27.0, *) {
            list = [
                Step(text: "단축어 앱에서 **+ 버튼**을 누르고 **편집**을 눌러요"),
                Step(text: "동작 목록의 **자동화**에서 **앱**을 골라요"),
                Step(text: "\(name) **하나만** 고르고 **열릴 때**를 선택해요. 자동화가 켜져 있는지도 봐 주세요"),
            ]
        } else {
            list = [
                Step(text: "단축어 앱에서 **자동화** 탭을 열어요"),
                Step(text: "**+ 버튼**을 누르고 **앱**을 골라요"),
                Step(text: "\(name) **하나만** 고르고 **열릴 때**, **즉시 실행**을 선택해요", note: "앱마다 자동화를 따로 만들어야 해요"),
                Step(text: "**새로운 빈 자동화**를 눌러요"),
            ]
        }
        return list + [
            Step(text: "**동작 추가**에서 멈칫을 검색해 **멈칫 열기**를 골라요"),
            Step(text: "동작 안의 **앱**을 눌러 \(Josa.eulReul(name)) 다시 골라요", note: "이 단계를 빼먹으면 작동하지 않아요"),
            Step(text: "완료를 누르고 \(Josa.eulReul(name)) 한 번 열어 봐요"),
        ]
    }

    var body: some View {
        NavigationStack {
            PageBody(heading: UiPageHeading(title: "\(app.label) 연결하기", sub: "한 번만 하면 돼요. 1분쯤 걸려요")) {
                ForEach(Array(steps.enumerated()), id: \.offset) { i, step in
                    HStack(alignment: .top, spacing: 12) {
                        Text("\(i + 1)").typo(13, .bold).foregroundStyle(Palette.skyCardText)
                            .frame(width: 24, height: 24).background(Palette.skyCard, in: .circle)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(step.text).typo(15).lineSpacing(4)
                            if let note = step.note { Text(note).typo(13).foregroundStyle(Palette.skyText) }
                        }
                    }
                    .padding(.vertical, 10)
                }
            } footer: {
                UiButton("단축어 앱 열기") { openURL(URL(string: "shortcuts://")!) }
            }
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("닫기") { dismiss() } } }
        }
        .environment(\.layout, layout.sheet)
        .foregroundStyle(Palette.fg)
        // 돌아왔을 때 연결돼 있으면 스스로 닫혀요.
        .onChange(of: engine.app(app.id)?.isConnected) { _, on in if on == true { dismiss() } }
    }
}
