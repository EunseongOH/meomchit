import XCTest
@testable import Meomchit

private final class FakeNotifier: Notifying {
    var left: [Int] = []
    var timeUps: [TimeInterval] = []
    func freeOpen(label: String, nth: Int, left: Int) { self.left.append(left) }
    func scheduleTimeUp(app: String, label: String, after seconds: TimeInterval) { timeUps.append(seconds) }
    func cancelTimeUp(app: String) {}
}

/// 단축어가 부르는 것과 같은 길로 하루의 흐름을 확인해요.
@MainActor
final class EngineTests: XCTestCase {
    private var root: URL!
    private var now: Now!
    private var notifier: FakeNotifier!

    override func setUp() async throws {
        root = URL.temporaryDirectory.appending(path: UUID().uuidString)
        now = Now(wall: Date(timeIntervalSince1970: 1_797_681_600), elapsedMs: 1_000_000)
        notifier = FakeNotifier()
    }

    private func wait(_ sec: Double) { now.wall += sec; now.elapsedMs += Int64(sec * 1000) }

    private func engine(_ change: (inout RestrictedApp) -> Void = { _ in }, onboarded: Bool = true) -> Engine {
        let e = Engine(store: Store(root: root), clock: { self.now })
        e.notifier = notifier
        var app = RestrictedApp(id: "yt", label: "유튜브", rule: .every, reentrySec: 0)
        change(&app)
        e.update { $0.settings.onboardingDone = onboarded; $0.apps = [app] }
        return e
    }

    func test제한하지않은앱은무시해요() {
        let e = engine()
        XCTAssertFalse(e.opened("other"))
        XCTAssertTrue(e.today.isEmpty)
    }

    func test그냥열횟수를다쓰면멈칫해요() {
        let e = engine { $0.rule = .nFree; $0.freeN = 2 }
        XCTAssertFalse(e.opened("yt")); wait(60)
        XCTAssertFalse(e.opened("yt")); wait(60)
        XCTAssertTrue(e.opened("yt"))
        XCTAssertEqual(notifier.left, [1, 0])
        XCTAssertNotNil(e.intervention)
    }

    func test통과하고다시열릴때멈칫이반복되지않아요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt"))
        e.pass(minutes: 5); e.leave()
        wait(1)
        XCTAssertFalse(e.opened("yt"), "멈칫이 다시 연 앱에서 또 멈칫하면 끝없이 돌아요")
        XCTAssertEqual(e.today.map(\.outcome), [.passed])
        XCTAssertEqual(notifier.timeUps, [300])
        wait(290)
        XCTAssertFalse(e.opened("yt"))
        wait(20)
        XCTAssertTrue(e.opened("yt"), "약속한 시간이 끝나면 다시 멈칫해요")
    }

    func test급한일은한번만열리고하루횟수가줄어요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt"))
        XCTAssertEqual(e.intervention?.today?.emergencyLeft, 2)
        e.emergency(reason: "work"); e.leave()
        wait(1)
        XCTAssertFalse(e.opened("yt"))
        wait(60)
        XCTAssertTrue(e.opened("yt"))
        XCTAssertEqual(e.intervention?.today?.emergencyLeft, 1)
    }

    func test그만두면참음이고나가면나감이에요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt")); e.giveUp(); e.leave()
        wait(1)
        XCTAssertTrue(e.opened("yt")); e.leave()
        XCTAssertEqual(e.today.map(\.outcome), [.gaveUp, .left])
    }

    func test쉬는동안은그냥열리고끝나면다시멈칫해요() {
        let e = engine()
        e.pause(.min15)
        XCTAssertFalse(e.opened("yt"))
        XCTAssertEqual(e.today.map(\.outcome), [.pausedOpen])
        wait(15 * 60)
        XCTAssertNil(e.pause)
        XCTAssertTrue(e.opened("yt"))
    }

    func test기기시계를바꿔도통과시간이늘지않아요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt")); e.pass(minutes: 5); e.leave()
        wait(301)
        now.wall -= 3600
        XCTAssertTrue(e.opened("yt"))
    }

    func test다시들어올때봐주기() {
        let e = engine { $0.rule = .nFree; $0.freeN = 1; $0.reentrySec = 60 }
        XCTAssertFalse(e.opened("yt"))
        wait(30)
        XCTAssertFalse(e.opened("yt"))
        XCTAssertEqual(e.today.count, 1)
        wait(40)
        XCTAssertTrue(e.opened("yt"))
    }

    func test처음설정중에는연결만확인해요() {
        let e = engine(onboarded: false)
        XCTAssertFalse(e.opened("yt"))
        XCTAssertTrue(e.app("yt")!.isConnected)
        XCTAssertTrue(e.today.isEmpty)
    }

    func test앱이꺼져도이어져요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt")); e.pass(minutes: 5); e.leave()
        wait(60)
        XCTAssertFalse(e.opened("yt"))
        let again = Engine(store: Store(root: root), clock: { self.now })
        again.notifier = notifier
        XCTAssertFalse(again.opened("yt"), "통과 시간이 저장돼 있어야 해요")
        XCTAssertEqual(again.today.map(\.outcome), [.passed])
    }

    func test멈칫화면에서앱이꺼지면나감이에요() {
        let e = engine()
        XCTAssertTrue(e.opened("yt"))
        let again = Engine(store: Store(root: root), clock: { self.now })
        again.refresh()
        XCTAssertEqual(again.today.map(\.outcome), [.left])
    }

    func test번갈아나와요() {
        let e = engine { $0.method = .both }
        XCTAssertTrue(e.opened("yt")); XCTAssertEqual(e.intervention?.method, .typing); e.giveUp(); e.leave()
        XCTAssertTrue(e.opened("yt")); XCTAssertEqual(e.intervention?.method, .meditation)
    }

    func test오늘하루쉬기는다음하루시작까지예요() {
        let span = PauseOption.today.span(from: now, dayStartMin: 240, zone: TimeZone(identifier: "UTC")!)
        XCTAssertEqual(span.durationMs, 16 * 3_600_000) // 정오부터 다음 날 오전 4시
    }
}
