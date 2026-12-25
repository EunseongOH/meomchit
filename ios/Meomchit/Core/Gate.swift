import Foundation

/// 앱 코드가 아는 기능 키. 서버 설정에 없는 키는 막지 않아요.
enum Feature: String {
    case restrictedApps = "restricted_apps.max"
    case sentences = "sentences.max"
    case historyDays = "history.days"
    case englishSentences = "sentence_packs.english"
    case timeWindows = "time_windows.max"
}

struct Entitlements: Decodable {
    struct Grant: Decodable {
        var enabled: Bool?
        /// nil이면 한도 없음
        var limit: Int?
    }
    var features: [String: Grant]
}

/// 화면과 엔진은 요금제 이름이나 한도 숫자를 직접 쓰지 않고 Gate에 물어봐요.
struct Gate {
    static let shared: Gate = {
        // 로그인이 붙기 전까지는 앱에 들어 있는 기본 설정(Android와 같은 파일)을 써요.
        let data = Bundle.main.url(forResource: "entitlements_default", withExtension: "json").flatMap { try? Data(contentsOf: $0) }
        return Gate(data.flatMap { try? JSONDecoder().decode(Entitlements.self, from: $0) } ?? Entitlements(features: [:]))
    }()

    private let entitlements: Entitlements
    init(_ entitlements: Entitlements) { self.entitlements = entitlements }

    /// 한도. nil이면 없음. 꺼진 기능은 0으로 봐요.
    func limit(_ feature: Feature) -> Int? {
        guard let grant = entitlements.features[feature.rawValue] else { return nil }
        return grant.enabled ?? true ? grant.limit : 0
    }

    /// current = 지금 쓰고 있는 수. 하나 더 추가할 수 있는지 물을 때 써요.
    func allows(_ feature: Feature, current: Int = 0) -> Bool {
        limit(feature).map { current < $0 } ?? true
    }
}
