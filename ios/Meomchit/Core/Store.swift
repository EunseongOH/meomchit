import Foundation

/// 기기에만 저장하는 기록. 설정과 규칙은 한 파일, 시도는 날짜마다 한 파일이라 오래 써도 저장이 느려지지 않아요.
final class Store {
    struct State: Codable, Equatable {
        var settings = AppSettings()
        var apps: [RestrictedApp] = []
        var sentences: [MySentence] = []
        var session = Snapshot.Session()
        var recentSentences: [String] = []
    }

    private let root: URL
    private var attemptsDir: URL { root.appending(path: "attempts") }
    private var stateFile: URL { root.appending(path: "state.json") }

    init(root: URL = .applicationSupportDirectory.appending(path: "meomchit")) {
        self.root = root
        try? FileManager.default.createDirectory(at: attemptsDir, withIntermediateDirectories: true)
    }

    func loadState() -> State {
        guard let data = try? Data(contentsOf: stateFile) else { return State() }
        if let state = try? JSONDecoder().decode(State.self, from: data) { return state }
        // 읽지 못한 파일을 새 값으로 덮어 지우지 않게 따로 남겨 둬요.
        try? FileManager.default.moveItem(at: stateFile, to: root.appending(path: "state-broken-\(Int(Date().timeIntervalSince1970)).json"))
        return State()
    }

    func save(_ state: State) { write(state, to: stateFile) }

    func loadAttempts() -> [String: [Attempt]] {
        let files = (try? FileManager.default.contentsOfDirectory(at: attemptsDir, includingPropertiesForKeys: nil)) ?? []
        return files.reduce(into: [:]) { days, file in
            guard let list = try? JSONDecoder().decode([Attempt].self, from: Data(contentsOf: file)) else { return }
            days[file.deletingPathExtension().lastPathComponent] = list
        }
    }

    func save(_ attempts: [Attempt], day: String) { write(attempts, to: attemptsDir.appending(path: "\(day).json")) }

    func deleteAttempts() {
        try? FileManager.default.removeItem(at: attemptsDir)
        try? FileManager.default.createDirectory(at: attemptsDir, withIntermediateDirectories: true)
    }

    private func write(_ value: some Encodable, to url: URL) {
        do { try JSONEncoder().encode(value).write(to: url, options: .atomic) } catch { print("멈칫 저장 실패: \(error)") }
    }
}
