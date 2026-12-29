import AppIntents

/// 단축어에서 고르는 앱. 멈칫에서 제한한 앱만 나와요.
struct RestrictedAppChoice: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "제한한 앱"
    static let defaultQuery = RestrictedAppQuery()

    let id: String
    let label: String
    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(label)") }
}

struct RestrictedAppQuery: EntityQuery {
    @MainActor func entities(for identifiers: [String]) async throws -> [RestrictedAppChoice] {
        // 제한을 끈 앱도 이름을 찾아 줘요. 못 찾으면 남아 있는 자동화가 열 때마다 오류를 내요.
        identifiers.map { id in RestrictedAppChoice(id: id, label: Engine.shared.app(id)?.label ?? CatalogApp.find(id)?.label ?? id) }
    }

    @MainActor func suggestedEntities() async throws -> [RestrictedAppChoice] {
        Engine.shared.apps.map { RestrictedAppChoice(id: $0.id, label: $0.label) }
    }
}

/// "앱을 열 때" 자동화에 넣는 동작.
/// 뒤에서 먼저 판정하고, 멈칫 화면이 필요할 때만 앱을 앞으로 꺼내요. 그냥 열어도 되면 아무 일도 일어나지 않아요.
struct OpenMeomchitIntent: AppIntent {
    static let title: LocalizedStringResource = "멈칫 열기"
    static let description = IntentDescription("제한한 앱을 열 때 쉼이가 먼저 인사해요.")
    static let supportedModes: IntentModes = [.background, .foreground(.dynamic)]

    @Parameter(title: "앱", requestValueDialog: "어떤 앱을 열 때 멈칫할까요?")
    var app: RestrictedAppChoice

    static var parameterSummary: some ParameterSummary { Summary("\(\.$app) 열 때 멈칫") }

    @MainActor func perform() async throws -> some IntentResult {
        guard Engine.shared.opened(app.id) else { return .result() }
        do {
            try await continueInForeground(alwaysConfirm: false)
        } catch {
            // 화면을 띄우지 못했으면 나간 것으로 끝내고, 앱은 그대로 쓰게 둬요.
            Engine.shared.leave()
            throw error
        }
        return .result()
    }
}
