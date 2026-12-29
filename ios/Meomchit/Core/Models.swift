import Foundation

/// 시도 결과. Android의 Outcome과 같은 이름이에요. 개발 스펙 5.1.
enum Outcome: String, Codable, CaseIterable {
    case passed = "PASSED", freeOpen = "FREE_OPEN", emergency = "EMERGENCY", gaveUp = "GAVE_UP", left = "LEFT"
    case pausedOpen = "PAUSED_OPEN", unlockedOpen = "UNLOCKED_OPEN", outsideWindow = "OUTSIDE_WINDOW", pending = "PENDING"

    /// 시도 결과 중 "연 것"
    static let opened: Set<Outcome> = [.passed, .freeOpen, .emergency, .pausedOpen, .unlockedOpen, .outsideWindow]
    /// 멈칫 화면을 본 시도
    static let intervened: Set<Outcome> = [.passed, .gaveUp, .left, .emergency, .pending]
}

enum Method: String, Codable { case typing = "TYPING", meditation = "MEDITATION" }

/// 제한한 앱과 그 앱의 규칙
struct RestrictedApp: Codable, Identifiable, Equatable {
    enum Rule: String, Codable { case every = "EVERY", nFree = "N_FREE" }
    enum MethodChoice: String, Codable { case typing = "TYPING", meditation = "MEDITATION", both = "BOTH" }
    enum WindowMode: String, Codable { case always = "ALWAYS", windows = "WINDOWS" }

    var id: String
    var label: String
    var rule: Rule = .nFree
    var freeN = 3
    var method: MethodChoice = .typing
    var meditationSec = 60
    /// nil이면 매번 물어봐요
    var passMinutes: Int?
    var reentrySec = 60
    var notifyFree = true
    /// 많이 열수록 조금씩 길게
    var escalate = true
    var windowMode: WindowMode = .always
    var windows: [TimeWindow] = []
    /// 이 앱에서만 뺀 문장 모음
    var packsOff: Set<SentencePackId> = []
    /// 단축어가 이 앱으로 멈칫을 마지막으로 부른 때. nil이면 아직 연결되지 않았어요.
    var connectedAt: Date?

    var isConnected: Bool { connectedAt != nil }
}

/// 실행 시도 하나
struct Attempt: Codable, Identifiable, Equatable {
    var id = UUID()
    var app: String
    var startedAt: Date
    /// yyyy-MM-dd, dayKey()로만 계산해요
    var dayKey: String
    var outcome: Outcome
    var method: Method?
    var durationMs: Int?
    /// 급한 일로 열 때 고른 이유(선택). 기록에만 남아요.
    var emergencyReason: String?
}

/// 내 문장. apps가 비어 있으면 모든 앱에서 나와요.
struct MySentence: Codable, Identifiable, Equatable {
    static let maxChars = 100

    var id = UUID()
    var text: String
    var apps: Set<String> = []
    var enabled = true

    func applies(to app: String) -> Bool { apps.isEmpty || apps.contains(app) }
    static func canSave(_ text: String) -> Bool {
        !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && text.count <= maxChars
    }
}

/// 멈칫이 준비한 문장 모음
enum SentencePackId: String, Codable, CaseIterable, Identifiable {
    case basic, korean, world, english
    var id: String { rawValue }
    /// 처음에 켜져 있는 모음. 영어는 원하는 사람만 켜요.
    static let defaultOn: Set<SentencePackId> = [.basic, .korean, .world]

    /// 앱 상세에서 모음 하나를 빼거나 다시 넣은 뒤의 "뺀 모음". 나올 문장이 하나도 없게 되면 nil이에요.
    static func toggledOff(on: Set<Self>, off: Set<Self>, id: Self, hasMine: Bool) -> Set<Self>? {
        if off.contains(id) { return off.subtracting([id]) }
        if !hasMine && on.subtracting(off).subtracting([id]).isEmpty { return nil }
        return off.union([id])
    }
}

struct AppSettings: Codable, Equatable {
    var dayStartMin = 240
    var onboardingDone = false
    /// 모든 앱을 합친 하루 횟수
    var emergencyPerDay = 2
    var strictMode = false
    var pause: Span?
    var sentencePacks = SentencePackId.defaultOn
    var goals: Set<String> = []
}

/// 기기 시계를 바꿔도 흔들리지 않는 기간. 재부팅하면 elapsed가 0부터라 끝난 것으로 봐요.
struct Span: Codable, Equatable {
    var startedElapsedMs: Int64
    var durationMs: Int64
    /// 화면에 보여줄 끝 시각
    var untilWall: Date

    init(from now: Now, durationMs: Int64) {
        startedElapsedMs = now.elapsedMs
        self.durationMs = durationMs
        untilWall = now.wall.addingTimeInterval(Double(durationMs) / 1000)
    }

    func isActive(_ now: Now) -> Bool {
        now.elapsedMs >= startedElapsedMs && now.elapsedMs - startedElapsedMs < durationMs
    }
}

struct Now {
    var wall: Date
    var elapsedMs: Int64

    /// CLOCK_MONOTONIC_RAW는 잠든 시간도 세요. Android의 elapsedRealtime과 같아요.
    static func current() -> Now {
        Now(wall: Date(), elapsedMs: Int64(clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW) / 1_000_000))
    }
}

/// 하루 시작 시간을 반영한 날짜 키. 하루 시작이 오전 4시면 19일 오전 3시는 18일이에요.
func dayKey(_ at: Date, zone: TimeZone = .current, dayStartMin: Int) -> String {
    var calendar = Calendar(identifier: .gregorian)
    calendar.timeZone = zone
    let c = calendar.dateComponents([.year, .month, .day], from: at.addingTimeInterval(-Double(dayStartMin) * 60))
    return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
}

/// 이름 뒤 조사. 한글이 아닌 글자로 끝나면 받침 없는 쪽으로 봐요.
enum Josa {
    private static func hasBatchim(_ word: String) -> Bool {
        guard let c = word.trimmingCharacters(in: .whitespaces).unicodeScalars.last?.value, (0xAC00...0xD7A3).contains(c) else { return false }
        return (c - 0xAC00) % 28 != 0
    }
    static func eulReul(_ word: String) -> String { word + (hasBatchim(word) ? "을" : "를") }
    static func eunNeun(_ word: String) -> String { word + (hasBatchim(word) ? "은" : "는") }
}

/// 적용 시간대 하나. days는 월요일이 1번 비트(1), 일요일이 7번 비트(64)예요.
/// 끝이 시작보다 이르면 다음 날 아침까지 이어지고, 같으면 하루 종일이에요.
struct TimeWindow: Codable, Equatable, Hashable, Identifiable {
    static let weekdays = 0b0011111, weekend = 0b1100000, everyDay = 0b1111111

    var id = UUID()
    var days: Int
    var startMin: Int
    var endMin: Int

    func hasDay(_ isoDay: Int) -> Bool { days & (1 << (isoDay - 1)) != 0 }

    /// isoDay: 월 1 ~ 일 7, minute: 0 ~ 1439
    func covers(isoDay: Int, minute: Int) -> Bool {
        if startMin == endMin { return hasDay(isoDay) }
        if startMin < endMin { return hasDay(isoDay) && minute >= startMin && minute < endMin }
        return (hasDay(isoDay) && minute >= startMin) || (hasDay(isoDay == 1 ? 7 : isoDay - 1) && minute < endMin)
    }
}

/// 규칙이 느슨해졌는지. 엄격 모드에서는 느슨하게 바꿀 때 문장을 따라 써야 해요.
enum RuleDiff {
    static func isLooser(_ old: RestrictedApp, _ new: RestrictedApp) -> Bool {
        let oldFree = old.rule == .nFree ? old.freeN : 0
        let newFree = new.rule == .nFree ? new.freeN : 0
        return newFree > oldFree
            || new.meditationSec < old.meditationSec
            || (old.escalate && !new.escalate)
            || new.reentrySec > old.reentrySec
            || (old.windowMode == .always && new.windowMode != .always)
            || (old.windowMode == .windows && new.windowMode == .windows && old.windows != new.windows)
            || (old.passMinutes != nil && old.passMinutes! < (new.passMinutes ?? 0))
    }
}
