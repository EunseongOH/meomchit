import Foundation

/// iOS는 설치된 앱 목록을 알려주지 않아서 많이 고르는 앱을 미리 담아 둬요.
/// scheme은 멈칫을 마친 뒤 그 앱을 다시 열 때 써요. 없는 앱은 직접 돌아가야 해요.
struct CatalogApp: Identifiable, Hashable {
    var id: String
    var label: String
    var scheme: String?
    var color: UInt32

    static let all: [CatalogApp] = [
        .init(id: "instagram", label: "인스타그램", scheme: "instagram", color: 0xD6336C),
        .init(id: "youtube", label: "유튜브", scheme: "youtube", color: 0xE03131),
        .init(id: "tiktok", label: "틱톡", scheme: "snssdk1233", color: 0x343A40),
        .init(id: "x", label: "X", scheme: "twitter", color: 0x495057),
        .init(id: "threads", label: "스레드", scheme: "barcelona", color: 0x212529),
        .init(id: "netflix", label: "넷플릭스", scheme: "nflx", color: 0xC92A2A),
        .init(id: "coupang", label: "쿠팡", scheme: "coupang", color: 0xE8590C),
        .init(id: "facebook", label: "페이스북", scheme: "fb", color: 0x1971C2),
        .init(id: "discord", label: "디스코드", scheme: "discord", color: 0x5F3DC4),
        .init(id: "reddit", label: "레딧", scheme: "reddit", color: 0xD9480F),
    ]

    static func find(_ id: String) -> CatalogApp? { all.first { $0.id == id } }

    /// 목록에 없는 앱. 이름이 같으면 같은 앱으로 봐요.
    static func custom(_ name: String) -> CatalogApp {
        CatalogApp(id: "custom:" + name.lowercased(), label: name, scheme: nil, color: 0x6B717C)
    }
}
