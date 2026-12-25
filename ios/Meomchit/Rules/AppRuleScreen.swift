import SwiftUI

/// AppRule: 앱 상세의 규칙. 바꾼 값은 저장을 눌러야 적용돼요.
struct AppRuleScreen: View {
    private enum Sheet: String, Identifiable { case sentences, meditation, pass, reentry; var id: String { rawValue } }

    var id: String
    @Environment(Engine.self) private var engine
    @Environment(\.dismiss) private var dismiss
    @State private var draft: RestrictedApp?
    @State private var sheet: Sheet?
    @State private var loosening = false
    @State private var removing: RestrictedApp?
    @State private var guide: RestrictedApp?
    @Environment(\.layout) private var layout

    var body: some View {
        Group {
            if let d = draft {
                PageBody(measure: .wide) { rules(d) } footer: { UiButton("저장") { save(d) } }
            } else { Color.white }
        }
        // 넓은 화면에서는 제목이 탭 아래 한 줄을 더 차지해요. 이름은 바로 아래에도 있어서 빼요.
        .navigationTitle(layout.isCompact ? draft?.label ?? "" : "").navigationBarTitleDisplayMode(.inline)
        .onAppear { if draft == nil { draft = engine.app(id) } }
        .sheet(item: $sheet) { s in if let d = draft { optionSheet(s, d) } }
        .sheet(item: $guide) { IOSManualGuideScreen(app: $0) }
        .fullScreenCover(isPresented: $loosening) {
            let label = draft?.label ?? ""
            TypeToConfirm(title: "규칙을 풀기 전에 한 번 더", message: "엄격 모드라 문장을 따라 써야 규칙을 느슨하게 바꿀 수 있어요.",
                          target: "나는 \(label) 규칙을 느슨하게 바꾸기로 했다.", confirmLabel: "저장") { commit() }
        }
        .fullScreenCover(item: $removing) { app in LoosenConfirmScreen(app: app) { engine.removeApp(app.id); dismiss() } }
    }

    private func bind<T>(_ key: WritableKeyPath<RestrictedApp, T>, _ d: RestrictedApp) -> Binding<T> {
        Binding { (draft ?? d)[keyPath: key] } set: { draft?[keyPath: key] = $0 }
    }

    @ViewBuilder private func rules(_ d: RestrictedApp) -> some View {
        let t = HomeModel.totals(engine.today.filter { $0.app == id })
        HStack(spacing: 12) {
            UiAppIcon(id: id, label: d.label, size: 48)
            VStack(alignment: .leading) {
                Text(d.label).typo(20, .bold)
                Text("오늘 \(t.attempts)번 열려고 했고 \(t.gaveUp)번 참았어요").typo(14).foregroundStyle(Palette.fgSecondary)
            }
        }
        .padding(.vertical, 12)
        TwoPane { whenRules(d) } trailing: { howRules(d) }
    }

    @ViewBuilder private func whenRules(_ d: RestrictedApp) -> some View {
        UiSectionLabel("언제 멈칫할까요")
        VStack(spacing: 8) {
            UiSelectCard("열 때마다", detail: "바로 멈칫 화면이 떠요", on: d.rule == .every) { draft?.rule = .every }
            UiSelectCard("정한 횟수가 지나면", detail: "그 전까지는 멈칫 없이 그냥 열려요", on: d.rule == .nFree) { draft?.rule = .nFree }
            if d.rule == .nFree {
                UiStepper(label: "하루에 그냥 열 횟수", value: bind(\.freeN, d), range: RuleOptions.freeRange)
                UiSwitchRow(title: "열 때 남은 횟수 알려주기", detail: "그냥 열 때 멈칫 알림이 떠요", on: bind(\.notifyFree, d))
            }
        }
        if !layout.twoPane { UiSectionDivider() }
    }

    @ViewBuilder private func howRules(_ d: RestrictedApp) -> some View {
        let typing = d.method != .meditation, meditation = d.method != .typing
        UiSectionLabel("멈칫 화면에서 할 일")
        Text("바꾸면 이 앱만 달라져요. 둘 다 켜면 번갈아 나와요").typo(13).foregroundStyle(Palette.fgTertiary).padding(.bottom, 8)
        VStack(spacing: 8) {
            // 둘 중 하나는 꼭 켜져 있어요.
            UiSelectCard("문장 따라 쓰기", on: typing, mode: .check) { if meditation { draft?.method = typing ? .meditation : .both } }
            UiSelectCard("명상", on: meditation, mode: .check) { if typing { draft?.method = meditation ? .typing : .both } }
        }
        .padding(.bottom, 8)
        if typing { row("나오는 문장", detail: sentencesText(d)) { sheet = .sentences } }
        if meditation { row("명상 길이", value: RuleOptions.duration(d.meditationSec)) { sheet = .meditation } }
        row("통과하면 쓸 시간", value: RuleOptions.pass(d.passMinutes)) { sheet = .pass }
        UiSwitchRow(title: "많이 열수록 조금씩 길게", detail: "같은 날 여러 번 열면 문장과 명상이 길어져요", on: bind(\.escalate, d))
        row("다시 들어올 때 봐주기", detail: "연 뒤 정한 시간 안에 다시 들어오면 그냥 열려요", value: RuleOptions.reentry(d.reentrySec)) { sheet = .reentry }
        NavigationLink { TimeWindowsScreen(app: Binding { draft ?? d } set: { draft = $0 }) } label: {
            UiListRow(title: "적용 시간대", value: d.windowMode == .windows && !d.windows.isEmpty ? "시간대 \(d.windows.count)개" : "하루 종일")
        }
        .buttonStyle(.plain)
        UiSectionDivider()
        row("단축어 연결", value: engine.app(id)?.isConnected == true ? "연결됨" : "연결 전") { guide = engine.app(id) }
        row("이 앱 제한 끄기", detail: "끄기 전에 긴 문장을 한 번 따라 써요") { removing = engine.app(id) }
    }

    private func row(_ title: String, detail: String? = nil, value: String? = nil, action: @escaping () -> Void) -> some View {
        Button(action: action) { UiListRow(title: title, detail: detail, value: value) }.buttonStyle(.plain)
    }

    private var hasMine: Bool { engine.state.sentences.contains { $0.enabled && $0.applies(to: id) } }

    private func sentencesText(_ d: RestrictedApp) -> String {
        let packs = SentencePackId.allCases.filter { engine.settings.sentencePacks.contains($0) && !d.packsOff.contains($0) }.map(\.name)
        let names = (hasMine ? ["내 문장"] : []) + packs
        return names.isEmpty ? SentencePackId.basic.name : names.joined(separator: ", ")
    }

    @ViewBuilder private func optionSheet(_ s: Sheet, _ d: RestrictedApp) -> some View {
        switch s {
        case .sentences: PacksOffSheet(on: engine.settings.sentencePacks, off: d.packsOff, hasMine: hasMine) { draft?.packsOff = $0 }
        case .meditation:
            UiOptionSheet(title: "명상 길이", description: "이 앱에만 적용돼요. 기본값은 1분이에요",
                          options: RuleOptions.meditationSec.map { .init(value: $0, label: RuleOptions.duration($0)) }, picked: d.meditationSec) { draft?.meditationSec = $0 }
        case .pass:
            UiOptionSheet(title: "통과하면 쓸 시간", description: "시간이 끝나면 알림으로 알려드리고, 그다음에 열 때 다시 멈칫해요",
                          options: RuleOptions.passMinutes.map { .init(value: $0, label: RuleOptions.pass($0), detail: $0 == nil ? "통과할 때마다 고르는 화면이 나와요" : nil) },
                          picked: d.passMinutes) { draft?.passMinutes = $0 }
        case .reentry:
            UiOptionSheet(title: "다시 들어올 때 봐주기", description: "앱을 연 뒤 잠시 나갔다 올 때 다시 막을지 정해요",
                          options: RuleOptions.reentrySec.map { .init(value: $0, label: RuleOptions.reentry($0), detail: $0 == 0 ? "알림을 확인하러 나갔다 와도 다시 떠요" : "연 때부터 이 시간 안에 다시 들어오면 봐줘요") },
                          picked: d.reentrySec) { draft?.reentrySec = $0 }
        }
    }

    private func save(_ d: RestrictedApp) {
        if engine.settings.strictMode, let old = engine.app(id), RuleDiff.isLooser(old, d) { loosening = true } else { commit() }
    }

    private func commit() {
        if let draft { engine.updateApp(draft) }
        dismiss()
    }
}

/// OptSentences: 문장 탭에서 켜둔 모음 중 이 앱에서만 뺄 것을 골라요.
private struct PacksOffSheet: View {
    var on: Set<SentencePackId>
    @State var off: Set<SentencePackId>
    var hasMine: Bool
    var onSave: (Set<SentencePackId>) -> Void
    @State private var keepOne = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody {
            Text("나오는 문장").typo(20, .bold)
            Text(on.isEmpty ? "문장 탭에서 켜둔 문장 모음이 없어요" : "문장 탭에서 켜둔 모음이에요. 끄면 이 앱에서만 나오지 않아요").typo(14).foregroundStyle(Palette.fgSecondary)
            ForEach(SentencePackId.allCases.filter(on.contains)) { id in
                UiSwitchRow(title: id.name, on: Binding { !off.contains(id) } set: { _ in
                    let next = SentencePackId.toggledOff(on: on, off: off, id: id, hasMine: hasMine)
                    keepOne = next == nil
                    if let next { off = next }
                })
            }
            if keepOne { Text("이 앱에 나올 문장이 하나는 있어야 해요").typo(13).foregroundStyle(Palette.fgSecondary) }
        } footer: { UiButton("저장") { onSave(off); dismiss() } }
    }
}

/// LoosenConfirm: 제한 끄기 전 확인
struct LoosenConfirmScreen: View {
    var app: RestrictedApp
    var onConfirm: () -> Void
    var body: some View {
        TypeToConfirm(title: "\(app.label) 제한 끄기", message: "아래 문장을 똑같이 쓰면 바로 꺼져요. 기록은 그대로 남아요. 단축어 앱에 만든 자동화는 직접 지워 주세요.",
                      target: "나는 지금 \(app.label) 제한을 끄기로 했고, 이건 충분히 생각하고 내린 결정이다.", confirmLabel: "제한 끄기", onConfirm: onConfirm)
    }
}

/// TimeWindows: 적용 시간대
struct TimeWindowsScreen: View {
    @Binding var app: RestrictedApp
    @Environment(Engine.self) private var engine
    @State private var editing: TimeWindow?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 8) {
                UiSectionLabel("적용 시간")
                UiSelectCard("하루 종일", detail: "언제 열어도 멈칫해요", on: app.windowMode == .always) { app.windowMode = .always }
                UiSelectCard("정한 시간에만", detail: "그 밖의 시간엔 그냥 열려요", on: app.windowMode == .windows) { app.windowMode = .windows }
                if app.windowMode == .windows {
                    UiSectionLabel("시간대").padding(.top, 12)
                    ForEach(app.windows) { w in
                        Button { editing = w } label: { UiListRow(title: RuleOptions.window(w)) }.buttonStyle(.plain)
                    }
                    if app.windows.isEmpty { UiCallout(text: "시간대가 없으면 하루 종일 멈칫해요") }
                    UiButton("시간대 추가", variant: .weak, large: false) { editing = TimeWindow(days: TimeWindow.weekdays, startMin: 22 * 60, endMin: 7 * 60) }
                        .disabled(!engine.gate.allows(.timeWindows, current: app.windows.count))
                    Text("겹치면 하나로 합쳐서 적용해요").typo(13).foregroundStyle(Palette.fgTertiary)
                }
                Text("앞 화면에서 저장을 눌러야 적용돼요").typo(13).foregroundStyle(Palette.fgTertiary)
            }
            .padding(.vertical, 16).pageMargin().readable()
        }
        .background(.white)
        .navigationTitle("적용 시간대").navigationBarTitleDisplayMode(.inline)
        .sheet(item: $editing) { w in
            TimeWindowSheet(window: w, isNew: !app.windows.contains { $0.id == w.id }) { next in
                if let i = app.windows.firstIndex(where: { $0.id == next.id }) { app.windows[i] = next } else { app.windows.append(next) }
            } onDelete: { app.windows.removeAll { $0.id == w.id } }
        }
    }
}

private struct TimeWindowSheet: View {
    @State var window: TimeWindow
    var isNew: Bool
    var onSave: (TimeWindow) -> Void
    var onDelete: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody {
            Text(isNew ? "시간대 추가" : "시간대 고치기").typo(20, .bold)
            UiSectionLabel("요일")
            HStack(spacing: 6) {
                ForEach(0..<7, id: \.self) { i in
                    let on = window.days & (1 << i) != 0
                    Button { window.days ^= 1 << i } label: {
                        Text(RuleOptions.dayNames[i]).typo(14, .bold).foregroundStyle(on ? .white : Palette.fgSecondary)
                            .frame(maxWidth: .infinity, minHeight: 44).background(on ? Palette.control : Palette.gray100, in: .rect(cornerRadius: 10))
                    }
                    .buttonStyle(.plain).accessibilityLabel("\(RuleOptions.dayNames[i])요일").accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            DatePicker("시작", selection: time(\.startMin), displayedComponents: .hourAndMinute)
            DatePicker("끝", selection: time(\.endMin), displayedComponents: .hourAndMinute)
            Text(window.startMin == window.endMin ? "시작과 끝이 같으면 하루 종일이에요" : window.endMin < window.startMin ? "다음 날 \(RuleOptions.clock(window.endMin))까지" : " ")
                .typo(13).foregroundStyle(Palette.fgTertiary)
        } footer: {
            UiButton(isNew ? "추가하기" : "저장") { onSave(window); dismiss() }.disabled(window.days == 0)
            if !isNew { UiButton("지우기", variant: .ghost, large: false) { onDelete(); dismiss() } }
        }
        .environment(\.locale, Locale(identifier: "ko_KR"))
    }

    private func time(_ key: WritableKeyPath<TimeWindow, Int>) -> Binding<Date> {
        let start = Calendar.current.startOfDay(for: .now)
        return Binding { Calendar.current.date(bySettingHour: window[keyPath: key] / 60, minute: window[keyPath: key] % 60, second: 0, of: start) ?? start }
        set: {
            let c = Calendar.current.dateComponents([.hour, .minute], from: $0)
            window[keyPath: key] = c.hour! * 60 + c.minute!
        }
    }
}
