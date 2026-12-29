import SwiftUI
import UserNotifications

@main
struct MeomchitApp: App {
    @State private var engine = Engine.shared
    @Environment(\.scenePhase) private var phase

    init() {
        UNUserNotificationCenter.current().delegate = Notifier.shared
        #if DEBUG
        LaunchOptions.runTestTrigger()
        #endif
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .frame(maxWidth: LaunchOptions.windowWidth ?? .infinity)
                .environment(engine)
                .preferredColorScheme(.light)
                .tint(Palette.control)
        }
        .onChange(of: phase) { _, new in
            switch new {
            case .active: engine.refresh()
            // 멈칫 화면에서 아무것도 고르지 않고 나가면 "나감"으로 끝내요.
            case .background: engine.leave()
            default: break
            }
        }
    }
}

struct RootView: View {
    @Environment(Engine.self) private var engine
    @State private var window = CGSize.zero

    var body: some View {
        ZStack {
            // 키보드가 올라와도 바뀌지 않는 창 전체 크기를 재요.
            Color.white.onGeometryChange(for: CGSize.self) { $0.size } action: { window = $0 }.ignoresSafeArea()
            if window.width > 0 { screens.environment(\.layout, ScreenLayout(window: window)) }
        }
    }

    private var screens: some View {
        ZStack {
            if engine.settings.onboardingDone { MainTabs() } else { OnboardingFlow() }
            if let intervention = engine.intervention {
                InterventionView(intervention: intervention).id(intervention.id).background(.white)
            }
        }
        .typo(16)
        .foregroundStyle(Palette.fg)
        .background(.white)
    }
}

struct MainTabs: View {
    enum Tab: Hashable { case home, records, sentences, settings }
    @State private var tab = Tab.home

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { HomeScreen(onSettings: { tab = .settings }) }
                .tabItem { Label("홈", systemImage: "house") }.tag(Tab.home)
            NavigationStack { RecordsScreen() }
                .tabItem { Label("기록", systemImage: "chart.bar") }.tag(Tab.records)
            NavigationStack { SentencesScreen() }
                .tabItem { Label("문장", systemImage: "text.bubble") }.tag(Tab.sentences)
            NavigationStack { SettingsScreen() }
                .tabItem { Label("설정", systemImage: "gearshape") }.tag(Tab.settings)
        }
        .tint(Palette.fg)
    }
}
