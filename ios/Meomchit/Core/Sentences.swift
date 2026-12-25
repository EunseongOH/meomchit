import Foundation

/// 문장 따라 쓰기 비교. 띄어쓰기와 문장부호는 빼고, 영어는 대문자와 소문자를 같게 봐요(기능 명세 4.2).
enum Typing {
    private static func normalize(_ s: String) -> [Character] {
        Array(s.precomposedStringWithCanonicalMapping.lowercased().filter { $0.isLetter || $0.isNumber })
    }

    static func matchedPrefix(_ target: String, _ typed: String) -> Int {
        zip(normalize(target), normalize(typed)).prefix { $0 == $1 }.count
    }

    static func length(_ s: String) -> Int { normalize(s).count }

    static func isDone(_ target: String, _ typed: String) -> Bool {
        let t = normalize(target)
        return !t.isEmpty && normalize(typed) == t
    }

    /// 틀린 글자가 있는지. 마지막 글자는 아직 조합하는 중일 수 있어서 틀렸다고 하지 않아요.
    static func hasMistake(_ target: String, _ typed: String) -> Bool {
        matchedPrefix(target, typed) < length(typed) - 1 || length(typed) > length(target)
    }

    /// 붙여넣기 막기: 한 번에 두 글자 넘게 늘면 받지 않아요.
    static func acceptChange(_ old: String, _ new: String) -> Bool { new.count - old.count <= 2 }
}

/// 문장 모음의 문장 하나
struct BookSentence: Equatable, Identifiable {
    var text: String
    var author: String?
    var work: String?
    var book: String?
    /// 영어 문장의 우리말 뜻. 따라 쓰지 않고 보여주기만 해요.
    var meaning: String?

    var id: String { text }
    /// "윤동주, 서시"
    var source: String? {
        let parts = [author, work].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: ", ")
    }
    var workLine: String? { book == nil || book == work ? work : [work, book].compactMap { $0 }.joined(separator: ", ") }
}

/// 멈칫이 준비한 문장 전체. 앱 안의 classics.txt(Android와 같은 파일)에서 읽어요.
struct SentenceBook {
    static let basic = ["지금 이 앱을 여는 건 내가 정한 일이에요", "잠시 멈추면 하고 싶은 일이 보여요", "오늘의 나에게 시간을 조금 더 줄게요"]
        .map { BookSentence(text: $0) }

    static let shared: SentenceBook = {
        let text = Bundle.main.url(forResource: "classics", withExtension: "txt").flatMap { try? String(contentsOf: $0, encoding: .utf8) }
        var packs = parse(text ?? "")
        packs[.basic] = basic
        return SentenceBook(packs: packs)
    }()

    let packs: [SentencePackId: [BookSentence]]

    subscript(id: SentencePackId) -> [BookSentence] { packs[id] ?? [] }
    func sentences(_ ids: Set<SentencePackId>) -> [BookSentence] { SentencePackId.allCases.filter(ids.contains).flatMap { self[$0] } }
    func find(_ text: String) -> BookSentence? { packs.values.joined().first { $0.text == text } }

    /// `[korean]` 묶음 시작, `@작가|작품|실린 책` 아래 문장들의 출처, 나머지는 `문장|우리말 뜻`
    static func parse(_ text: String) -> [SentencePackId: [BookSentence]] {
        var packs: [SentencePackId: [BookSentence]] = [:]
        var pack: SentencePackId?
        var source: [String] = []
        func part(_ list: [String], _ i: Int) -> String? { list.indices.contains(i) && !list[i].isEmpty ? list[i] : nil }
        for line in text.split(whereSeparator: \.isNewline).map(String.init) {
            if line.trimmingCharacters(in: .whitespaces).isEmpty { continue }
            if line.hasPrefix("[") {
                pack = SentencePackId(rawValue: line.trimmingCharacters(in: CharacterSet(charactersIn: "[]")))
            } else if line.hasPrefix("@") {
                source = line.dropFirst().split(separator: "|", omittingEmptySubsequences: false).map(String.init)
            } else if let pack {
                let parts = line.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
                packs[pack, default: []].append(BookSentence(text: parts[0], author: part(source, 0), work: part(source, 1), book: part(source, 2), meaning: part(parts, 1)))
            }
        }
        return packs
    }
}

/// 멈칫 화면 문장 고르기
enum SentencePick {
    /// 여러 문장을 이어 써도 이 길이를 넘기지 않아요.
    static let maxLength = 100

    /// 내 문장 묶음과 켜둔 문장 모음 묶음. 둘 다 비면 fallback을 써요.
    static func pools(app: String, mine: [MySentence], packs: [String], fallback: [String]) -> [[String]] {
        let own = mine.filter { $0.enabled && $0.applies(to: app) }.map(\.text)
        let pools = [own, packs].filter { !$0.isEmpty }
        return pools.isEmpty ? [fallback] : pools
    }

    /// 최근에 나온 문장은 빼요. 남은 문장이 모자라면 빼지 않아요.
    static func fresh(_ pools: [[String]], recent: [String], count: Int) -> [[String]] {
        let left = pools.map { $0.filter { !recent.contains($0) } }.filter { !$0.isEmpty }
        return left.map(\.count).reduce(0, +) >= count ? left : pools
    }

    /// 출처를 먼저 고르고 그 안에서 문장을 골라요. 기본 문장이 많아도 내 문장이 묻히지 않아요.
    static func pick(_ pools: [[String]], count: Int) -> [String] {
        var left = pools.filter { !$0.isEmpty }.map { $0.shuffled() }
        var picked: [String] = []
        while picked.count < count, let i = left.indices.randomElement() {
            let next = left[i].removeLast()
            if left[i].isEmpty { left.remove(at: i) }
            let fits = picked.isEmpty || picked.map { $0.count + 1 }.reduce(0, +) + next.count <= maxLength
            if fits && !picked.contains(next) { picked.append(next) }
        }
        return picked
    }
}
