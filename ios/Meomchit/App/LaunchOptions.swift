import Foundation

/// UI 테스트에서만 쓰는 실행 인자. 출시 빌드에서는 아무 일도 하지 않아요.
enum LaunchOptions {
    static func makeStore() -> Store {
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-uitest-reset") {
            let root = URL.temporaryDirectory.appending(path: "uitest-\(UUID().uuidString)")
            let store = Store(root: root)
            if args.contains("-uitest-seed") { seed(store) }
            return store
        }
        #endif
        return Store()
    }

    /// 아이패드에서 좁은 창으로 쓸 때의 화면을 확인해요. 예: `-uitest-width 500`
    static var windowWidth: CGFloat? {
        #if DEBUG
        let width = UserDefaults.standard.double(forKey: "uitest-width")
        return width > 0 ? width : nil
        #else
        return nil
        #endif
    }

    #if DEBUG
    /// 단축어가 앱을 부른 것과 같은 길로 판정을 시작해요. 예: `-uitest-open youtube`
    @MainActor static func runTestTrigger() {
        guard let app = UserDefaults.standard.string(forKey: "uitest-open") else { return }
        _ = Engine.shared.opened(app)
    }

    private static func seed(_ store: Store) {
        var state = Store.State()
        state.settings.onboardingDone = true
        state.apps = [
            RestrictedApp(id: "instagram", label: "인스타그램", connectedAt: .now),
            RestrictedApp(id: "youtube", label: "유튜브", rule: .every, connectedAt: .now),
        ]
        // 화면을 찍을 때 늘 같은 문장이 나오게 해요.
        state.settings.sentencePacks = []
        state.sentences = [MySentence(text: "Rest first")]
        store.save(state)
        let outcomes: [Outcome] = [.gaveUp, .freeOpen, .gaveUp, .passed, .gaveUp, .freeOpen, .left]
        for (i, day) in HomeModel.recentDays(7, now: .now, dayStartMin: state.settings.dayStartMin).enumerated() {
            let n = [4, 7, 5, 6, 3, 5, 4][i]
            store.save((0..<n).map { k in
                Attempt(app: k % 2 == 0 ? "youtube" : "instagram", startedAt: .now.addingTimeInterval(Double(i - 6) * 86_400 - Double(n - k) * 60),
                        dayKey: day.key, outcome: outcomes[k])
            }, day: day.key)
        }
    }
    #endif
}
