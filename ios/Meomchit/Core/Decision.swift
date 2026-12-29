import Foundation

enum Decision: Equatable {
    case ignore
    /// outcome이 nil이면 새 시도로 세지 않아요(봐주기, 통과 시간 안).
    case allow(Outcome?)
    case intervene(Method)
}

/// 판정 시점의 상태. 순수 데이터라 테스트에서 그대로 만들 수 있어요.
struct Snapshot {
    var apps: [String: RestrictedApp]
    /// 오늘 시도
    var today: [Attempt] = []
    var session = Session()
    var pause: Span?
    var zone: TimeZone = .current

    /// 앱이 꺼졌다 켜져도 이어져야 해서 기기에 저장해요.
    struct Session: Codable, Equatable {
        /// 통과해서 쓸 수 있는 시간
        var pass: [String: Span] = [:]
        /// 마지막으로 열린 시각. iOS는 앱에서 나간 때를 알 수 없어서 연 때부터 봐주기 시간을 세요.
        var openedElapsedMs: [String: Int64] = [:]
        /// 멈칫이 앱을 다시 열어 준 직후. 이때 단축어가 또 부르는 것은 새로 연 것이 아니에요.
        var handoff: [String: Span] = [:]
    }

    func count(_ app: String, _ outcomes: Set<Outcome>) -> Int {
        today.count { $0.app == app && outcomes.contains($0.outcome) }
    }

    func withinReentryGrace(_ app: RestrictedApp, _ now: Now) -> Bool {
        guard app.reentrySec > 0, let opened = session.openedElapsedMs[app.id] else { return false }
        return now.elapsedMs >= opened && now.elapsedMs - opened <= Int64(app.reentrySec) * 1000
    }

    /// 정한 시간에만 멈칫하는 앱이 지금 시간대 밖인지. 시간대가 하나도 없으면 하루 종일로 봐요.
    func outsideWindow(_ app: RestrictedApp, _ now: Now) -> Bool {
        guard app.windowMode == .windows, !app.windows.isEmpty else { return false }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let c = calendar.dateComponents([.weekday, .hour, .minute], from: now.wall)
        let isoDay = (c.weekday! + 5) % 7 + 1
        return !app.windows.contains { $0.covers(isoDay: isoDay, minute: c.hour! * 60 + c.minute!) }
    }

    func freeOpensLeft(_ app: RestrictedApp) -> Int {
        app.rule == .nFree ? max(0, app.freeN - count(app.id, [.freeOpen])) : 0
    }

    func method(for app: RestrictedApp) -> Method {
        switch app.method {
        case .typing: .typing
        case .meditation: .meditation
        // 번갈아: 오늘 멈칫 화면을 본 횟수가 짝수면 문장, 홀수면 명상
        case .both: count(app.id, Outcome.intervened) % 2 == 0 ? .typing : .meditation
        }
    }
}

/// 판정 순서. 기능 명세 4.1. 서버를 부르지 않아요.
func decide(_ id: String, _ now: Now, _ s: Snapshot) -> Decision {
    guard let app = s.apps[id] else { return .ignore }
    if s.session.handoff[id]?.isActive(now) == true { return .allow(nil) }
    if s.withinReentryGrace(app, now) { return .allow(nil) }
    if s.session.pass[id]?.isActive(now) == true { return .allow(nil) }
    if s.outsideWindow(app, now) { return .allow(.outsideWindow) }
    if s.pause?.isActive(now) == true { return .allow(.pausedOpen) }
    if s.freeOpensLeft(app) > 0 { return .allow(.freeOpen) }
    return .intervene(s.method(for: app))
}

/// 많이 열수록 조금씩 길게
enum Escalation {
    private static let every = 3, maxStep = 2
    /// seenToday: 오늘 멈칫 화면을 본 횟수(지금 것 포함)
    static func step(seenToday: Int, on: Bool) -> Int { on ? min(max((seenToday - 1) / every, 0), maxStep) : 0 }
    static func meditationSec(base: Int, step: Int) -> Int { base + base / 2 * step }
    static func sentenceCount(step: Int) -> Int { 1 + step }
}
