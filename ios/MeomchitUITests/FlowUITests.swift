import XCTest

/// 실제 화면을 눌러 보며 흐름을 확인하고, 화면마다 그림을 남겨요.
final class FlowUITests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() { continueAfterFailure = false }
    override func tearDown() { XCUIDevice.shared.orientation = .portrait }

    private func onlyPad() throws { try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "아이패드에서만 확인해요") }

    private func shot(_ name: String) {
        // 가로에서 앱만 찍으면 절반이 잘려서 화면 전체를 찍어요. 그림은 옆으로 누워 있어요.
        let a = XCTAttachment(screenshot: XCUIDevice.shared.orientation.isLandscape ? XCUIScreen.main.screenshot() : app.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }

    private func launch(_ args: String...) {
        app.launchArguments = ["-uitest-reset", "-AppleLanguages", "(ko)", "-AppleLocale", "ko_KR"] + args
        app.launch()
    }

    private func tap(_ label: String, file: StaticString = #filePath, line: UInt = #line) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 10), "\(label) 버튼이 없어요", file: file, line: line)
        button.tap()
    }

    private func see(_ text: String, file: StaticString = #filePath, line: UInt = #line) {
        let found = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
        XCTAssertTrue(found.waitForExistence(timeout: 10), "\(text) 글자가 없어요", file: file, line: line)
    }

    private func select(_ prefix: String) {
        let button = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", prefix)).firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 10), "\(prefix) 항목이 없어요")
        button.tap()
    }

    func test처음설정부터홈까지() {
        launch()
        see("열기 전에, 한 박자"); shot("01-Splash")
        tap("시작하기"); see("안녕, 나는 쉼이야"); shot("02-Intro")
        tap("건너뛰기"); see("되찾고 싶나요"); select("잠들기 전"); shot("03-Goal")
        tap("다음"); see("쉼이를 불러요"); shot("04-IOSHowItWorks")
        tap("다음"); see("멈칫할까요"); select("인스타그램"); select("유튜브"); shot("05-IOSAppPick")
        tap("2개 선택 완료"); see("하나씩 연결해요"); shot("06-IOSAppSetup")
        tap("인스타그램 연결하기"); see("한 번만 하면 돼요"); shot("07-IOSManualGuide")
        tap("닫기"); tap("나중에 연결할게요")
        see("언제부터"); shot("08-RuleFirst")
        tap("다음"); see("무엇을 할까요"); shot("09-MethodPick")
        tap("다음"); see("실제 앱을 열지 않고"); shot("10-Preview")
        tap("건너뛰기"); see("준비 끝!"); shot("11-Done")
        tap("시작하기"); see("아직 연결되지 않았어요"); shot("12-MainFirstDay")
    }

    func test따라쓰고통과하기() {
        launch("-uitest-seed", "-uitest-open", "youtube")
        see("유튜브를 열려고 해요"); shot("20-Entry")
        tap("그래도 열기"); see("Rest first")
        let done = app.buttons["다 썼어요"]
        XCTAssertFalse(done.isEnabled)
        let field = app.textViews["typing-field"]
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        // 새 시뮬레이터의 키보드 사용법 안내가 화면을 가려요.
        let tip = app.buttons["Continue"].firstMatch
        if tip.waitForExistence(timeout: 2) { tip.tap() }
        field.typeText("rest")
        shot("21-Typing")
        XCTAssertFalse(done.isEnabled)
        field.typeText(" first")
        XCTAssertTrue(done.isEnabled)
        done.tap()
        see("얼마나 쓸까요"); shot("22-TimeSelect")
        select("5분")
        // 시뮬레이터에는 유튜브가 없어서 직접 돌아가라는 화면이 나와요.
        see("이제 유튜브를 열어도 돼요"); shot("23-GoBack")
        tap("닫기"); see("제한 중인 앱")
    }

    func test그만두기() {
        launch("-uitest-seed", "-uitest-open", "youtube")
        tap("그만둘래요")
        see("잘 참았어!"); shot("24-Success")
        tap("닫기"); see("제한 중인 앱"); shot("30-Main")
    }

    func test급한일() {
        launch("-uitest-seed", "-uitest-open", "youtube")
        select("급한 일이면"); see("급한 일로 바로 열까요"); shot("25-EmergencySheet")
        tap("멈칫 화면으로 돌아가기"); see("유튜브를 열려고 해요")
    }

    func test탭과설정화면() {
        launch("-uitest-seed")
        select("인스타그램"); see("언제 멈칫할까요"); shot("31-AppRule")
        app.navigationBars.buttons.firstMatch.tap()
        tap("잠시 쉬기"); see("쉬어갈까요"); shot("32-PauseSheet")
        tap("1시간 쉬기"); see("쉬는 중이에요"); shot("33-MainPaused")
        tap("기록"); see("최근 7일"); shot("34-Records")
        select("유튜브"); see("연 횟수"); shot("35-AppHistory")
        tap("문장"); see("멈칫 화면에 이렇게 나와요"); shot("36-Sentences")
        tap("문장 쓰기"); see("어떤 앱 앞에서"); shot("37-SentenceWrite")
        tap("취소"); select("한국 고전"); see("윤동주"); shot("38-PackDetail")
        tap("설정"); see("엄격 모드"); shot("39-Settings")
    }

    func test아이패드가로() throws {
        try onlyPad()
        XCUIDevice.shared.orientation = .landscapeLeft
        launch("-uitest-seed", "-uitest-open", "youtube")
        see("유튜브를 열려고 해요"); shot("50-Land-Entry")
        tap("그래도 열기"); see("Rest first"); shot("51-Land-Typing")
        tap("그만둘래요"); see("잘 참았어!"); shot("52-Land-Success")
        tap("닫기"); see("제한 중인 앱"); shot("53-Land-Main")
        select("인스타그램"); see("언제 멈칫할까요"); shot("54-Land-AppRule")
        app.navigationBars.buttons.firstMatch.tap()
        tap("기록"); see("최근 7일"); shot("55-Land-Records")
        tap("문장"); see("멈칫 화면에 이렇게 나와요"); shot("56-Land-Sentences")
        tap("설정"); see("엄격 모드"); shot("57-Land-Settings")
    }

    func test아이패드가로처음설정() throws {
        try onlyPad()
        XCUIDevice.shared.orientation = .landscapeLeft
        launch()
        tap("시작하기"); see("안녕, 나는 쉼이야"); shot("60-Land-Intro")
        tap("건너뛰기"); see("되찾고 싶나요"); shot("61-Land-Goal")
        tap("다음"); see("쉼이를 불러요"); shot("62-Land-IOSHowItWorks")
        tap("다음"); see("멈칫할까요"); select("인스타그램"); shot("63-Land-IOSAppPick")
        tap("1개 선택 완료"); see("하나씩 연결해요"); shot("64-Land-IOSAppSetup")
    }

    /// 다른 앱과 나란히 쓰는 좁은 창. 아이폰과 같은 배치가 나와야 해요.
    func test아이패드좁은창() throws {
        try onlyPad()
        launch("-uitest-seed", "-uitest-width", "400")
        see("제한 중인 앱"); shot("70-Narrow-Main")
        tap("기록"); see("최근 7일"); shot("71-Narrow-Records")
    }
}
