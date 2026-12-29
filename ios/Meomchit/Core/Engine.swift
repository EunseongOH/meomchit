import Foundation
import Observation

/// 멈칫 화면 하나에 필요한 값
struct Intervention: Identifiable, Equatable {
    struct Task: Equatable {
        var sentence: String
        var sources: [String]
        var meanings: [String]
        var meditationSec: Int
    }
    struct Today: Equatable {
        var attempts: Int, gaveUp: Int, opened: Int, emergencyLeft: Int, emergencyPerDay: Int
    }

    var id = UUID()
    var app: RestrictedApp
    var method: Method
    var task: Task
    var today: Today?
    /// 약속한 시간이 끝나서 뜬 화면
    var timeUp = false
    /// 온보딩의 미리 해보기. 기록하지 않아요.
    var preview = false
    var startedAt = Date()
}

/// 앱의 상태와 판정. 단축어와 화면이 같은 것을 써요.
@MainActor @Observable
final class Engine {
    static let shared = Engine(store: LaunchOptions.makeStore())

    private(set) var state: Store.State
    private(set) var days: [String: [Attempt]]
    var intervention: Intervention?
    /// 1초마다 바뀌지는 않지만, 앞으로 나올 때마다 날짜와 쉬기 상태를 다시 읽게 해요.
    private(set) var refreshedAt = Date()

    private let store: Store
    @ObservationIgnored var clock: () -> Now
    @ObservationIgnored var notifier: Notifying = Notifier.shared
    let gate = Gate.shared

    /// 멈칫이 앱을 다시 열어 준 뒤 단축어가 또 부를 때까지 기다려 주는 시간
    static let handoffMs: Int64 = 15_000

    init(store: Store, clock: @escaping () -> Now = Now.current) {
        self.store = store
        self.clock = clock
        state = store.loadState()
        days = store.loadAttempts()
        // 멈칫 화면이 떠 있는 채로 앱이 꺼졌던 시도는 나간 것으로 끝내요.
        for (day, list) in days where list.contains(where: { $0.outcome == .pending }) {
            days[day] = list.map { var a = $0; if a.outcome == .pending { a.outcome = .left }; return a }
            store.save(days[day]!, day: day)
        }
    }

    // MARK: 읽기

    var settings: AppSettings { state.settings }
    var apps: [RestrictedApp] { state.apps }
    var todayKey: String { dayKey(refreshedAt, dayStartMin: settings.dayStartMin) }
    var today: [Attempt] { (days[todayKey] ?? []).filter { $0.outcome != .pending } }
    var pause: Span? { _ = refreshedAt; return settings.pause.flatMap { $0.isActive(clock()) ? $0 : nil } }
    var allAttempts: [Attempt] { days.values.joined().filter { $0.outcome != .pending } }

    func app(_ id: String) -> RestrictedApp? { apps.first { $0.id == id } }
    func freeOpensLeft(_ app: RestrictedApp) -> Int { snapshot().freeOpensLeft(app) }

    func refresh() { refreshedAt = clock().wall }

    private func snapshot() -> Snapshot {
        Snapshot(apps: Dictionary(uniqueKeysWithValues: apps.map { ($0.id, $0) }), today: days[todayKey] ?? [], session: state.session, pause: settings.pause)
    }

    // MARK: 바꾸기

    func update(_ change: (inout Store.State) -> Void) {
        change(&state)
        store.save(state)
    }

    func updateApp(_ app: RestrictedApp) {
        update { s in
            guard let i = s.apps.firstIndex(where: { $0.id == app.id }) else { return }
            var next = app
            next.connectedAt = s.apps[i].connectedAt // 고치는 동안 단축어가 연결됐을 수 있어요.
            s.apps[i] = next
        }
    }

    func removeApp(_ id: String) {
        update { s in
            s.apps.removeAll { $0.id == id }
            s.session.pass[id] = nil
            s.session.openedElapsedMs[id] = nil
            s.session.handoff[id] = nil
        }
        notifier.cancelTimeUp(app: id)
    }

    func resetRecords() {
        days = [:]
        store.deleteAttempts()
    }

    func pause(_ option: PauseOption) {
        let now = clock()
        update { $0.settings.pause = option.span(from: now, dayStartMin: $0.settings.dayStartMin) }
        refresh()
    }

    func resume() { update { $0.settings.pause = nil } }

    private func append(_ attempt: Attempt) {
        days[attempt.dayKey, default: []].append(attempt)
        store.save(days[attempt.dayKey]!, day: attempt.dayKey)
    }

    // MARK: 판정

    /// 단축어가 "이 앱이 열렸어요"라고 알려줄 때마다 불러요. true면 멈칫 화면을 띄워야 해요.
    func opened(_ id: String) -> Bool {
        refresh()
        let now = clock()
        guard app(id) != nil else { return false }
        update { s in
            if let i = s.apps.firstIndex(where: { $0.id == id }) { s.apps[i].connectedAt = now.wall }
        }
        // 처음 설정하는 동안에는 연결됐는지만 확인해요.
        guard settings.onboardingDone, let app = app(id) else { return false }

        switch decide(id, now, snapshot()) {
        case .ignore: return false
        case .allow(let outcome):
            guard let outcome else { return false }
            append(Attempt(app: id, startedAt: now.wall, dayKey: todayKey, outcome: outcome))
            markOpened(id, now)
            if outcome == .freeOpen && app.notifyFree {
                notifier.freeOpen(label: app.label, nth: today.count { $0.app == id }, left: freeOpensLeft(app))
            }
            return false
        case .intervene(let method):
            leave() // 아직 떠 있던 멈칫 화면이 있으면 나간 것으로 끝내요.
            start(app, method: method, timeUp: false, now: now)
            return true
        }
    }

    /// 약속한 시간이 끝났다는 알림을 눌렀을 때
    func timeUp(_ id: String) {
        refresh()
        guard let app = app(id), intervention == nil else { return }
        update { $0.session.pass[id] = nil; $0.session.openedElapsedMs[id] = nil }
        start(app, method: snapshot().method(for: app), timeUp: true, now: clock())
    }

    private func start(_ app: RestrictedApp, method: Method, timeUp: Bool, now: Now) {
        let attempt = Attempt(app: app.id, startedAt: now.wall, dayKey: todayKey, outcome: .pending, method: method)
        append(attempt)
        intervention = Intervention(id: attempt.id, app: app, method: method, task: task(for: app), today: todaySummary(app.id), timeUp: timeUp, startedAt: now.wall)
    }

    func startPreview(label: String, method: Method) {
        let s = SentenceBook.basic.randomElement()!
        intervention = Intervention(app: RestrictedApp(id: "preview", label: label), method: method,
                                    task: .init(sentence: s.text, sources: [], meanings: [], meditationSec: 60), preview: true)
    }

    private func todaySummary(_ id: String) -> Intervention.Today {
        let all = days[todayKey] ?? []
        let mine = all.filter { $0.app == id }
        // 급한 일 횟수는 앱마다가 아니라 하루 전체로 세요.
        let used = all.count { $0.outcome == .emergency }
        return .init(attempts: mine.count, gaveUp: mine.count { $0.outcome == .gaveUp }, opened: mine.count { Outcome.opened.contains($0.outcome) },
                     emergencyLeft: max(0, settings.emergencyPerDay - used), emergencyPerDay: settings.emergencyPerDay)
    }

    private func task(for app: RestrictedApp) -> Intervention.Task {
        let book = SentenceBook.shared
        let step = Escalation.step(seenToday: snapshot().count(app.id, Outcome.intervened), on: app.escalate)
        let packs = book.sentences(settings.sentencePacks.subtracting(app.packsOff)).map(\.text)
        let pools = SentencePick.pools(app: app.id, mine: state.sentences, packs: packs, fallback: SentenceBook.basic.map(\.text))
        let count = Escalation.sentenceCount(step: step)
        let picked = SentencePick.pick(SentencePick.fresh(pools, recent: state.recentSentences, count: count), count: count)
        update { $0.recentSentences = Array(($0.recentSentences + picked).suffix(3)) }
        let found = picked.compactMap(book.find)
        var sources: [String] = []
        for s in found.compactMap(\.source) where !sources.contains(s) { sources.append(s) }
        return .init(sentence: picked.joined(separator: " "), sources: sources, meanings: found.compactMap(\.meaning),
                     meditationSec: Escalation.meditationSec(base: app.meditationSec, step: step))
    }

    // MARK: 멈칫 화면의 결과

    private func finish(_ outcome: Outcome, reason: String? = nil) {
        guard let i = intervention, !i.preview, let day = days.first(where: { $0.value.contains { $0.id == i.id } })?.key,
              let index = days[day]!.firstIndex(where: { $0.id == i.id }), days[day]![index].outcome == .pending else { return }
        days[day]![index].outcome = outcome
        days[day]![index].durationMs = Int(clock().wall.timeIntervalSince(i.startedAt) * 1000)
        days[day]![index].emergencyReason = reason
        store.save(days[day]!, day: day)
    }

    private func markOpened(_ id: String, _ now: Now) { update { $0.session.openedElapsedMs[id] = now.elapsedMs } }

    func pass(minutes: Int) {
        guard let i = intervention else { return }
        finish(.passed)
        if !i.preview {
            let now = clock()
            let span = Span(from: now, durationMs: Int64(minutes) * 60_000)
            update {
                $0.session.pass[i.app.id] = span
                $0.session.handoff[i.app.id] = Span(from: now, durationMs: Self.handoffMs)
            }
            notifier.scheduleTimeUp(app: i.app.id, label: i.app.label, after: Double(minutes) * 60)
        }
    }

    /// 급한 일 바로 열기. 통과 시간 없이 열고, 나갔다 오면 다시 판정해요.
    func emergency(reason: String?) {
        guard let i = intervention else { return }
        finish(.emergency, reason: reason)
        if !i.preview { update { $0.session.handoff[i.app.id] = Span(from: clock(), durationMs: Self.handoffMs) } }
    }

    func giveUp() { finish(.gaveUp) }

    /// 아무것도 고르지 않고 나갔을 때. 이미 결과가 정해졌으면 그대로 두고 화면만 닫아요.
    func leave() {
        finish(.left)
        intervention = nil
    }
}

/// 잠시 쉬기 시간
enum PauseOption: Int, CaseIterable, Identifiable {
    case min15, hour1, today
    var id: Int { rawValue }

    var label: String {
        switch self { case .min15: "15분"; case .hour1: "1시간"; case .today: "오늘 하루" }
    }
    /// 엄격 모드에서 쉬기 전에 따라 쓰는 문장
    var strictSentence: String {
        switch self {
        case .min15: "15분만 쉬고 다시 돌아올게요."
        case .hour1: "한 시간만 쉬고 다시 돌아올게요."
        case .today: "오늘 하루만 쉬고 내일 다시 돌아올게요."
        }
    }

    func span(from now: Now, dayStartMin: Int, zone: TimeZone = .current) -> Span {
        switch self {
        case .min15: return Span(from: now, durationMs: 15 * 60_000)
        case .hour1: return Span(from: now, durationMs: 60 * 60_000)
        case .today:
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = zone
            let next = calendar.nextDate(after: now.wall, matching: DateComponents(hour: dayStartMin / 60, minute: dayStartMin % 60), matchingPolicy: .nextTime)!
            return Span(from: now, durationMs: Int64(next.timeIntervalSince(now.wall) * 1000))
        }
    }
}
