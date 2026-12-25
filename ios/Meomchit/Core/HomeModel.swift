import Foundation

/// 홈과 기록 화면의 숫자 계산
enum HomeModel {
    struct Totals: Equatable { var attempts = 0, gaveUp = 0, opened = 0 }

    static func totals(_ list: [Attempt]) -> Totals {
        Totals(attempts: list.count { $0.outcome != .pending }, gaveUp: list.count { $0.outcome == .gaveUp }, opened: list.count { Outcome.opened.contains($0.outcome) })
    }

    /// 쉼이 말풍선. 오늘 참은 횟수에 따라 바뀌어요.
    static func bubble(_ t: Totals) -> String {
        if t.attempts == 0 { return "이제 내가 지켜볼게" }
        if t.gaveUp >= 3 { return "벌써 \(t.gaveUp)번이나 참았어! 이 기세 좋아" }
        return t.gaveUp >= 1 ? "잘하고 있어" : "오늘도 같이 해보자"
    }

    /// 오늘을 포함한 최근 n일의 날짜 키. 오래된 날부터예요.
    static func recentDays(_ n: Int, now: Date, dayStartMin: Int, zone: TimeZone = .current) -> [(key: String, date: Date)] {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return (0..<n).reversed().map { back in
            let date = calendar.date(byAdding: .day, value: -back, to: now)!
            return (dayKey(date, zone: zone, dayStartMin: dayStartMin), date.addingTimeInterval(-Double(dayStartMin) * 60))
        }
    }
}
