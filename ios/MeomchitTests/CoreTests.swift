import XCTest
@testable import Meomchit

final class CoreTests: XCTestCase {
    private let seoul = TimeZone(identifier: "Asia/Seoul")!
    private func date(_ s: String) -> Date { ISO8601DateFormatter().date(from: s)! }

    func test날짜키() {
        XCTAssertEqual(dayKey(date("2026-12-18T18:00:00Z"), zone: seoul, dayStartMin: 240), "2026-12-18")
        XCTAssertEqual(dayKey(date("2026-12-18T19:00:00Z"), zone: seoul, dayStartMin: 240), "2026-12-19")
        XCTAssertEqual(dayKey(date("2026-12-18T15:00:00Z"), zone: seoul, dayStartMin: 0), "2026-12-19")
    }

    func test조사() {
        XCTAssertEqual(Josa.eulReul("인스타그램"), "인스타그램을")
        XCTAssertEqual(Josa.eulReul("유튜브"), "유튜브를")
        XCTAssertEqual(Josa.eulReul("X"), "X를")
    }

    func test시간대() {
        let night = TimeWindow(days: TimeWindow.weekdays, startMin: 22 * 60, endMin: 7 * 60)
        XCTAssertTrue(night.covers(isoDay: 5, minute: 23 * 60))
        XCTAssertTrue(night.covers(isoDay: 6, minute: 6 * 60))
        XCTAssertFalse(night.covers(isoDay: 6, minute: 23 * 60))
        XCTAssertFalse(night.covers(isoDay: 1, minute: 6 * 60))
        XCTAssertTrue(TimeWindow(days: TimeWindow.weekend, startMin: 0, endMin: 0).covers(isoDay: 7, minute: 0))
    }

    func test따라쓰기비교() {
        let target = "잠시 멈추면, 하고 싶은 일이 보여요."
        XCTAssertTrue(Typing.isDone(target, "잠시멈추면 하고싶은 일이 보여요"))
        XCTAssertEqual(Typing.matchedPrefix(target, "잠시멈춰"), 3)
        XCTAssertFalse(Typing.isDone(target, "잠시 멈추면"))
        XCTAssertTrue(Typing.isDone("Things do not change; we change.", "things do not change we change"))
        XCTAssertTrue(Typing.acceptChange("잠시", "잠시 멈"))
        XCTAssertFalse(Typing.acceptChange("", target))
    }

    func test조합중인글자는틀렸다고하지않아요() {
        XCTAssertFalse(Typing.hasMistake("잠시 멈추면", "잠ㅅ"))
        XCTAssertTrue(Typing.hasMistake("잠시 멈추면", "잠자고"))
    }

    func test많이열수록길게() {
        XCTAssertEqual(Escalation.step(seenToday: 10, on: false), 0)
        XCTAssertEqual(Escalation.step(seenToday: 3, on: true), 0)
        XCTAssertEqual(Escalation.step(seenToday: 4, on: true), 1)
        XCTAssertEqual(Escalation.step(seenToday: 30, on: true), 2)
        XCTAssertEqual(Escalation.meditationSec(base: 60, step: 1), 90)
    }

    func test문장고르기() {
        let mine = [MySentence(text: "인스타 전용", apps: ["insta"]), MySentence(text: "모든 앱"), MySentence(text: "꺼둠", enabled: false)]
        XCTAssertEqual(SentencePick.pools(app: "yt", mine: mine, packs: ["고전"], fallback: ["기본"]), [["모든 앱"], ["고전"]])
        XCTAssertEqual(SentencePick.pools(app: "yt", mine: [], packs: [], fallback: ["기본"]), [["기본"]])
        XCTAssertEqual(SentencePick.pick([["하나", "둘"]], count: 5).count, 2)
    }

    func test문장파일이앱안에있어요() {
        XCTAssertEqual(SentenceBook.shared[.korean].first?.source, "윤동주, 서시")
        XCTAssertFalse(SentenceBook.shared[.world].isEmpty)
        XCTAssertNotNil(SentenceBook.shared[.english].first?.meaning)
    }

    func test기본요금제설정을읽어요() {
        XCTAssertNotNil(Gate.shared.limit(.restrictedApps))
        XCTAssertNil(Gate.shared.limit(.timeWindows))
        XCTAssertTrue(Gate.shared.allows(.englishSentences))
        let gate = Gate(Entitlements(features: ["sentences.max": .init(enabled: true, limit: 2), "history.days": .init(enabled: false, limit: nil)]))
        XCTAssertTrue(gate.allows(.sentences, current: 1))
        XCTAssertFalse(gate.allows(.sentences, current: 2))
        XCTAssertEqual(gate.limit(.historyDays), 0)
    }

    func test글꼴과그림이앱안에있어요() {
        for name in ["Pretendard-Regular", "Pretendard-Medium", "Pretendard-SemiBold", "Pretendard-Bold"] { XCTAssertNotNil(UIFont(name: name, size: 16), name) }
        for mood in ["calm", "stop", "breathe", "worried", "cheer", "cheer2"] {
            let path = Bundle.main.path(forResource: "shimi_\(mood)", ofType: "webp")
            XCTAssertNotNil(path.flatMap(UIImage.init(contentsOfFile:)), mood)
        }
    }

    func test규칙이느슨해졌는지() {
        let app = RestrictedApp(id: "a", label: "A")
        var next = app
        next.freeN = app.freeN + 1
        XCTAssertTrue(RuleDiff.isLooser(app, next))
        XCTAssertFalse(RuleDiff.isLooser(next, app))
    }

    func test창너비에따른배치() {
        let phone = ScreenLayout(window: CGSize(width: 402, height: 874))
        let padPortrait = ScreenLayout(window: CGSize(width: 820, height: 1180))
        let padLandscape = ScreenLayout(window: CGSize(width: 1180, height: 820))
        let padNarrow = ScreenLayout(window: CGSize(width: 590, height: 820))

        XCTAssertEqual(phone.size, .compact)
        XCTAssertEqual(padNarrow.size, .compact)
        XCTAssertEqual(padPortrait.size, .medium)
        XCTAssertEqual(padLandscape.size, .expanded)
        XCTAssertFalse(padPortrait.twoPane)
        XCTAssertTrue(padLandscape.twoPane)
        XCTAssertFalse(padLandscape.sheet.twoPane)
        XCTAssertEqual(phone.fontSize(16), 16)
        XCTAssertEqual(padPortrait.fontSize(16), 18)
    }
}
