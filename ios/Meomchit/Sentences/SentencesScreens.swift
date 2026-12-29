import SwiftUI

/// Sentences: 문장 탭. 멈칫 화면에 나올 문장을 미리 보고, 내 문장과 문장 모음을 켜고 꺼요.
struct SentencesScreen: View {
    @Environment(Engine.self) private var engine
    @State private var preview: String?
    @State private var writing: MySentence?
    @State private var notice: String?
    @Environment(\.layout) private var layout

    private var mine: [MySentence] { engine.state.sentences }
    private var packs: Set<SentencePackId> { engine.settings.sentencePacks }
    /// 하나는 켜 둬야 해요. 지금 켜진 것이 둘 이상일 때만 끌 수 있어요.
    private var canTurnOff: Bool { mine.count(where: \.enabled) + packs.count > 1 }
    private var pools: [[String]] {
        [mine.filter(\.enabled).map(\.text), SentenceBook.shared.sentences(packs).map(\.text)].filter { !$0.isEmpty }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("문장").typo(24, .bold).padding(.bottom, 16).accessibilityAddTraits(.isHeader)
                TwoPane {
                    previewCard
                    HStack {
                        Text("내 문장").typo(18, .bold).accessibilityAddTraits(.isHeader)
                        Spacer()
                        Button { writing = MySentence(text: "") } label: {
                            Label("문장 쓰기", systemImage: "plus").typo(14, .bold).foregroundStyle(Palette.skyText).frame(minHeight: 44).contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.top, 20)
                    if mine.isEmpty { UiCallout(text: "나한테 해주고 싶은 말을 적어 두면 멈칫 화면에 나와요.", icon: "pencil") }
                    ForEach(mine) { s in
                        toggleRow(title: s.text, detail: appsLine(s), on: s.enabled) { toggle(s) } label: { text in
                            Button { writing = s } label: { text }.buttonStyle(.plain)
                        }
                    }
                } trailing: {
                    Text("문장 모음").typo(18, .bold).padding(.top, layout.twoPane ? 12 : 28).accessibilityAddTraits(.isHeader)
                    Text("켜둔 문장이 번갈아 나와요. 앱 상세에서 앱마다 뺄 수 있어요").typo(13).foregroundStyle(Palette.fgTertiary).padding(.top, 2)
                    ForEach(SentencePackId.allCases) { id in
                        if id != .english || packs.contains(id) || engine.gate.allows(.englishSentences) {
                            toggleRow(title: id.name, detail: id.quote, on: packs.contains(id)) { toggle(id) } label: { text in
                                NavigationLink { PackDetailScreen(id: id) } label: { text }.buttonStyle(.plain)
                            }
                        }
                    }
                }
            }
            .padding(.vertical, 16).pageMargin().readable(.wide)
        }
        .background(.white)
        .overlay(alignment: .bottom) {
            if let notice {
                Text(notice).typo(14).foregroundStyle(.white).padding(.horizontal, 16).padding(.vertical, 12)
                    .background(Palette.neutralCta, in: .rect(cornerRadius: 10)).padding(16).transition(.opacity)
            }
        }
        .task(id: notice) {
            guard notice != nil else { return }
            try? await Task.sleep(for: .seconds(3))
            if !Task.isCancelled { withAnimation { notice = nil } }
        }
        .onChange(of: pools, initial: true) { if preview == nil || !pools.joined().contains(preview!) { preview = SentencePick.pick(pools, count: 1).first } }
        .sheet(item: $writing) { s in SentenceWriteScreen(sentence: s, isNew: !mine.contains { $0.id == s.id }) }
    }

    private var previewCard: some View {
        let book = preview.flatMap(SentenceBook.shared.find)
        return VStack(alignment: .leading, spacing: 0) {
            Text("멈칫 화면에 이렇게 나와요").typo(13, .bold).foregroundStyle(Palette.skyCardText)
            VStack(alignment: .leading, spacing: 6) {
                Text(preview ?? "").typo(18, .bold).lineSpacing(6)
                Text(book.map { $0.source ?? SentencePackId.basic.name } ?? "내 문장").typo(13).foregroundStyle(Palette.fgSecondary)
            }
            .frame(maxWidth: .infinity, minHeight: 92, alignment: .leading).padding(.top, 12)
            Button { preview = SentencePick.pick(SentencePick.fresh(pools, recent: [preview ?? ""], count: 1), count: 1).first } label: {
                Label("다른 문장 보기", systemImage: "arrow.clockwise").typo(14, .bold).foregroundStyle(Palette.skyCardText).frame(minHeight: 44).contentShape(.rect)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 18).padding(.top, 18).padding(.bottom, 6)
        .background(Palette.skyCard, in: .rect(cornerRadius: 18))
        .overlay(alignment: .topTrailing) { Mascot(.calm, 68).offset(x: -12, y: -12) }
        .padding(.top, 12)
    }

    private func toggleRow(title: String, detail: String, on: Bool, toggle: @escaping () -> Void, @ViewBuilder label: (AnyView) -> some View) -> some View {
        HStack(spacing: 12) {
            label(AnyView(
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).typo(16, .medium)
                    Text(detail).typo(13).foregroundStyle(Palette.fgTertiary)
                }
                .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 12).contentShape(.rect)
            ))
            Toggle("\(title) 보여주기", isOn: Binding { on } set: { _ in toggle() }).labelsHidden().tint(Palette.control)
        }
    }

    private func appsLine(_ s: MySentence) -> String {
        let labels = engine.apps.filter { s.apps.contains($0.id) }.map(\.label)
        return labels.isEmpty ? "모든 앱" : labels.joined(separator: ", ")
    }

    private func say(_ text: String) { withAnimation { notice = text } }

    private func toggle(_ s: MySentence) {
        if s.enabled && !canTurnOff { return say("하나는 켜 둬야 멈칫 화면에 문장이 나와요") }
        if !s.enabled && !engine.gate.allows(.sentences, current: mine.count(where: \.enabled)) {
            return say("내 문장은 \(engine.gate.limit(.sentences) ?? 0)개까지 켜둘 수 있어요")
        }
        engine.update { state in if let i = state.sentences.firstIndex(where: { $0.id == s.id }) { state.sentences[i].enabled.toggle() } }
    }

    private func toggle(_ id: SentencePackId) {
        if packs.contains(id) && !canTurnOff { return say("하나는 켜 둬야 멈칫 화면에 문장이 나와요") }
        engine.update { $0.settings.sentencePacks.formSymmetricDifference([id]) }
    }
}

/// SentenceWrite, SentenceEdit: 내 문장 쓰기와 고치기
struct SentenceWriteScreen: View {
    @State var sentence: MySentence
    var isNew: Bool
    @State private var confirmDelete = false
    @Environment(\.layout) private var layout
    @Environment(Engine.self) private var engine
    @Environment(\.dismiss) private var dismiss
    private let suggestions = ["지금 이게 제일 중요해?", "지금 이걸 열면 30분이 사라져", "내일 아침의 나는 고마워할까?", "하려던 일부터 끝내자"]

    private var atLimit: Bool { isNew && !engine.gate.allows(.sentences, current: engine.state.sentences.count(where: \.enabled)) }

    var body: some View {
        NavigationStack {
            PageBody {
                HStack { Mascot(.calm, 64); UiBubble("나한테 해주고 싶은 말을 적어줘") }.padding(.bottom, 12)
                TextField("예) 지금 이걸 열면 30분이 사라져", text: $sentence.text, axis: .vertical)
                    .typo(18).lineLimit(3...6).padding(14)
                    .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.disabled) }
                HStack {
                    Text("길수록 따라 쓰는 시간도 길어져요").foregroundStyle(Palette.fgTertiary)
                    Spacer()
                    Text("\(sentence.text.count) / \(MySentence.maxChars)").foregroundStyle(sentence.text.count > MySentence.maxChars ? Palette.criticalWeakFg : Palette.fgSecondary)
                }
                .typo(13).padding(.vertical, 6)
                Text("어떤 앱 앞에서 보여줄까요").typo(16, .bold).padding(.top, 16)
                VStack(spacing: 6) {
                    UiSelectCard("모든 앱", on: sentence.apps.isEmpty, mode: .check) { sentence.apps = [] }
                    ForEach(engine.apps) { app in
                        UiSelectCard(app.label, on: sentence.apps.contains(app.id), mode: .check) { sentence.apps.formSymmetricDifference([app.id]) }
                    }
                }
                .padding(.top, 8)
                Text("막히면 골라서 고쳐 써요").typo(16, .bold).padding(.top, 20)
                VStack(alignment: .leading, spacing: 8) {
                    ForEach(suggestions, id: \.self) { s in
                        Button { sentence.text = s } label: {
                            Text(s).typo(14).padding(.horizontal, 14).frame(minHeight: 44).background(Palette.gray100, in: .capsule)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.top, 8)
                if atLimit { UiCallout(text: "내 문장은 \(engine.gate.limit(.sentences) ?? 0)개까지 켜둘 수 있어요", brand: true).padding(.top, 16) }
            } footer: {
                UiButton("저장", action: save).disabled(!MySentence.canSave(sentence.text) || atLimit)
                if !isNew { UiButton("지우기", variant: .critical, large: false) { confirmDelete = true } }
            }
            .navigationTitle(isNew ? "내 문장 쓰기" : "문장 고치기").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } } }
            .alert("이 문장을 지울까요?", isPresented: $confirmDelete) {
                Button("지우기", role: .destructive, action: delete)
                Button("취소", role: .cancel) {}
            }
        }
        .environment(\.layout, layout.sheet)
        .foregroundStyle(Palette.fg)
    }

    private func save() {
        var next = sentence
        next.text = next.text.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "\n", with: " ")
        engine.update { s in if let i = s.sentences.firstIndex(where: { $0.id == next.id }) { s.sentences[i] = next } else { s.sentences.insert(next, at: 0) } }
        dismiss()
    }

    private func delete() {
        engine.update { s in
            s.sentences.removeAll { $0.id == sentence.id }
            // 켜둔 문장이 하나도 남지 않으면 기본 문장을 켜요(기능 명세 6.3).
            if s.settings.sentencePacks.isEmpty && !s.sentences.contains(where: \.enabled) { s.settings.sentencePacks = [.basic] }
        }
        dismiss()
    }
}

/// PackDetail: 문장 모음 상세. 작가별로 묶어 보여줘요.
struct PackDetailScreen: View {
    var id: SentencePackId

    private var groups: [(author: String?, list: [BookSentence])] {
        SentenceBook.shared[id].reduce(into: []) { groups, s in
            if let i = groups.firstIndex(where: { $0.author == s.author }) { groups[i].list.append(s) } else { groups.append((s.author, [s])) }
        }
    }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                UiPageHeading(title: id.name, sub: id.detail(SentenceBook.shared[id].count))
                ForEach(Array(groups.enumerated()), id: \.offset) { _, group in
                    if let author = group.author { Text(author).typo(18, .bold).padding(.top, 24).accessibilityAddTraits(.isHeader) }
                    ForEach(group.list) { s in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(s.text).lineSpacing(5)
                            if let meaning = s.meaning { Text(meaning).typo(14).foregroundStyle(Palette.fgSecondary) }
                            if let work = s.workLine { Text(work).typo(13).foregroundStyle(Palette.fgTertiary) }
                        }
                        .padding(.vertical, 10)
                    }
                }
            }
            .padding(.vertical, 16).pageMargin().readable()
        }
        .background(.white).navigationBarTitleDisplayMode(.inline)
    }
}
