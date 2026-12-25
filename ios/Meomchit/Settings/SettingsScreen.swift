import SwiftUI
import UIKit
import UserNotifications

struct SettingsScreen: View {
    private enum Sheet: String, Identifiable { case dayStart, emergency; var id: String { rawValue } }
    @Environment(Engine.self) private var engine
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var phase
    @State private var sheet: Sheet?
    @State private var strictOff = false
    @State private var resetting = false
    @State private var notification = UNAuthorizationStatus.notDetermined

    var body: some View {
        let s = engine.settings
        let connected = engine.apps.count { $0.isConnected }
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("설정").typo(24, .bold).padding(.bottom, 8).accessibilityAddTraits(.isHeader)
                UiSectionLabel("제한")
                UiSwitchRow(title: "엄격 모드", detail: "규칙을 풀거나 쉴 때도 문장을 따라 써요", on: Binding { s.strictMode } set: { on in
                    if on { engine.update { $0.settings.strictMode = true } } else { strictOff = true }
                })
                row("급한 일 바로 열기", detail: s.emergencyPerDay == 0 ? "쓰지 않아요" : "모든 앱 합쳐 하루 \(s.emergencyPerDay)번", value: nil) { sheet = .emergency }
                row("하루 시작 시간", detail: "횟수가 이 시간에 다시 0이 돼요", value: s.dayStartMin == 0 ? "자정" : RuleOptions.clock(s.dayStartMin)) { sheet = .dayStart }
                UiSectionDivider()
                UiSectionLabel("연결")
                NavigationLink { SetupFromSettings() } label: { UiListRow(title: "단축어 연결", value: "\(connected) / \(engine.apps.count)") }.buttonStyle(.plain)
                row("알림", detail: "남은 횟수와 약속한 시간이 끝난 것을 알려드려요", value: notification == .authorized ? "켜짐" : "꺼짐") {
                    if notification == .notDetermined {
                        Task { _ = await Notifier.shared.requestPermission(); notification = await Notifier.shared.status() }
                    } else { openURL(URL(string: UIApplication.openNotificationSettingsURLString)!) }
                }
                UiSectionDivider()
                UiSectionLabel("정보")
                link("이용약관", "https://meomchit.sortify.kr/terms/")
                link("개인정보 처리방침", "https://meomchit.sortify.kr/privacy/")
                UiListRow(title: "버전 정보", value: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String, chevron: false)
                row("기록 초기화", value: nil) { resetting = true }
            }
            .padding(.vertical, 16).pageMargin().readable()
        }
        .background(.white)
        .task(id: phase) { notification = await Notifier.shared.status() }
        .sheet(item: $sheet) { which in
            switch which {
            case .emergency:
                UiOptionSheet(title: "급한 일 바로 열기", description: "문장이나 명상 없이 바로 여는 횟수예요",
                              options: [0, 1, 2, 3].map { .init(value: $0, label: $0 == 0 ? "쓰지 않기" : "하루 \($0)번") }, picked: s.emergencyPerDay) { n in
                    engine.update { $0.settings.emergencyPerDay = n }
                }
            case .dayStart:
                UiOptionSheet(title: "하루 시작 시간", description: "오늘 횟수가 이 시각에 새로 시작돼요",
                              options: stride(from: 0, through: 360, by: 60).map { .init(value: $0, label: $0 == 0 ? "자정" : "오전 \($0 / 60)시") }, picked: s.dayStartMin) { m in
                    engine.update { $0.settings.dayStartMin = m }
                }
            }
        }
        .fullScreenCover(isPresented: $strictOff) {
            TypeToConfirm(title: "엄격 모드 끄기", message: "아래 문장을 똑같이 쓰면 엄격 모드가 꺼져요.", target: "나는 엄격 모드를 끄고 규칙을 스스로 지키기로 했다.", confirmLabel: "엄격 모드 끄기") {
                engine.update { $0.settings.strictMode = false }
            }
        }
        .alert("기록을 모두 지울까요?", isPresented: $resetting) {
            Button("지우기", role: .destructive) { engine.resetRecords() }
            Button("취소", role: .cancel) {}
        } message: { Text("지금까지의 시도와 참음 기록이 사라지고 되돌릴 수 없어요. 제한 규칙은 그대로 남아요.") }
    }

    private func row(_ title: String, detail: String? = nil, value: String?, action: @escaping () -> Void) -> some View {
        Button(action: action) { UiListRow(title: title, detail: detail, value: value) }.buttonStyle(.plain)
    }
    private func link(_ title: String, _ url: String) -> some View { row(title, value: nil) { openURL(URL(string: url)!) } }
}

private struct SetupFromSettings: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View { IOSAppSetupScreen { dismiss() } }
}
