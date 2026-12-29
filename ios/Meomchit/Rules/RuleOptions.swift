import Foundation

/// 앱 규칙 선택지와 보여줄 말
enum RuleOptions {
    static let freeRange = 1...10
    static let meditationSec = [30, 60, 180]
    static let passMinutes: [Int?] = [nil, 5, 15, 30]
    static let reentrySec = [0, 60, 300]

    static func duration(_ sec: Int) -> String { sec < 60 ? "\(sec)초" : "\(sec / 60)분" }
    static func pass(_ min: Int?) -> String { min.map { "\($0)분" } ?? "매번 물어보기" }
    static func reentry(_ sec: Int) -> String { sec == 0 ? "바로 다시 멈칫" : "\(sec / 60)분 안이면 봐주기" }

    static func clock(_ min: Int) -> String {
        let h = min / 60, m = min % 60
        return "\(h < 12 ? "오전" : "오후") \((h + 11) % 12 + 1):" + String(format: "%02d", m)
    }

    static let dayNames = ["월", "화", "수", "목", "금", "토", "일"]
    static func days(_ days: Int) -> String {
        switch days {
        case TimeWindow.everyDay: "매일"
        case TimeWindow.weekdays: "평일"
        case TimeWindow.weekend: "주말"
        default: dayNames.enumerated().filter { days & (1 << $0.offset) != 0 }.map(\.element).joined(separator: ", ")
        }
    }
    static func window(_ w: TimeWindow) -> String {
        w.startMin == w.endMin ? "\(days(w.days)) 하루 종일" : "\(days(w.days)) \(clock(w.startMin)) ~ \(w.endMin < w.startMin ? "다음 날 " : "")\(clock(w.endMin))"
    }
}

extension SentencePackId {
    var name: String {
        switch self { case .basic: "기본 문장"; case .korean: "한국 고전"; case .world: "해외 고전"; case .english: "영어 원문" }
    }
    /// 이름 아래에 보여줄 대표 문장
    var quote: String {
        switch self {
        case .basic: "잠시 멈추면 하고 싶은 일이 보여요"
        case .korean: "타고 남은 재가 다시 기름이 됩니다"
        case .world: "미루는 사이에 인생은 지나가 버린다."
        case .english: "Things do not change; we change."
        }
    }
    func detail(_ n: Int) -> String {
        switch self {
        case .basic: "멈칫이 건네는 짧은 말 \(n)개예요."
        case .korean: "한국 시와 산문에서 고른 문장 \(n)개예요."
        case .world: "오래 사랑받은 해외 책에서 고른 문장 \(n)개예요."
        case .english: "영어 그대로 따라 쓰는 문장 \(n)개예요. 대문자와 소문자는 구분하지 않아요."
        }
    }
}
