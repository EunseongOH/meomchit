import SwiftUI

/// 기록. 최근 7일(오늘 포함)의 요일별 시도와 앱별 합계예요.
struct RecordsScreen: View {
    @Environment(Engine.self) private var engine
    @Environment(\.layout) private var layout
    private var barMax: CGFloat { layout.isCompact ? 96 : layout.twoPane ? 200 : 160 }

    var body: some View {
        let days = HomeModel.recentDays(7, now: engine.refreshedAt, dayStartMin: engine.settings.dayStartMin)
        let byDay = days.map { HomeModel.totals(engine.days[$0.key] ?? []) }
        let attempts = days.flatMap { engine.days[$0.key] ?? [] }
        let totals = HomeModel.totals(attempts)
        let most = max(byDay.map(\.attempts).max() ?? 0, 1)

        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("기록").typo(24, .bold).accessibilityAddTraits(.isHeader)
                Text("최근 7일").typo(14).foregroundStyle(Palette.fgSecondary)
                TwoPane {
                    Text("\(totals.gaveUp)번 참았어요").typo(28, .bold).foregroundStyle(Palette.skyText).padding(.top, 16)
                    Text("시도 \(totals.attempts)번 중").typo(14).foregroundStyle(Palette.fgSecondary)
                    HStack(alignment: .bottom, spacing: 0) {
                        ForEach(days.indices, id: \.self) { i in
                            bar(byDay[i], most: most, date: days[i].date, isToday: i == days.count - 1)
                        }
                    }
                    .padding(.top, 20)
                    HStack(spacing: 6) {
                        legend(Palette.sky, "참음")
                        legend(Palette.disabled, "열림").padding(.leading, 8)
                    }
                    .padding(.top, 10)
                } trailing: {
                    Text("앱별").typo(18, .bold).padding(.top, layout.twoPane ? 16 : 28).padding(.bottom, 4).accessibilityAddTraits(.isHeader)
                    ForEach(engine.apps) { app in
                        let t = HomeModel.totals(attempts.filter { $0.app == app.id })
                        NavigationLink { AppHistoryScreen(id: app.id) } label: {
                            HStack(spacing: 12) {
                                UiAppIcon(id: app.id, label: app.label)
                                UiListRow(title: app.label, detail: "\(t.attempts)번 중 \(t.gaveUp)번 참았어요")
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(.vertical, 16).pageMargin().readable(.wide)
        }
        .background(.white)
    }

    private func bar(_ t: HomeModel.Totals, most: Int, date: Date, isToday: Bool) -> some View {
        let height = t.attempts == 0 ? 4 : barMax * CGFloat(t.attempts) / CGFloat(most)
        let day = date.formatted(.dateTime.weekday(.narrow).locale(Locale(identifier: "ko_KR")))
        return VStack(spacing: 4) {
            Text("\(t.attempts)").typo(11).foregroundStyle(isToday && t.attempts > 0 ? Palette.fg : Palette.fgTertiary)
            ZStack(alignment: .bottom) {
                Palette.disabled
                Palette.sky.frame(height: t.attempts == 0 ? 0 : height * CGFloat(t.gaveUp) / CGFloat(t.attempts))
            }
            .frame(width: layout.isCompact ? 20 : 32, height: height).clipShape(.rect(cornerRadius: 6))
            Text(day).typo(12, isToday ? .bold : .regular).foregroundStyle(isToday ? Palette.fg : Palette.fgSecondary).padding(.top, 4)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(day)요일, 시도 \(t.attempts)번, 참음 \(t.gaveUp)번")
    }

    private func legend(_ color: Color, _ text: String) -> some View {
        HStack(spacing: 6) {
            color.frame(width: 10, height: 10).clipShape(.rect(cornerRadius: 3))
            Text(text).typo(12).foregroundStyle(Palette.fgSecondary)
        }
    }
}

/// AppHistory: 앱별 기록
struct AppHistoryScreen: View {
    var id: String
    @Environment(Engine.self) private var engine

    var body: some View {
        // 한도보다 오래된 기록은 지우지 않고 가려 둬요.
        let limit = engine.gate.limit(.historyDays)
        let oldest = limit.map { HomeModel.recentDays($0, now: engine.refreshedAt, dayStartMin: engine.settings.dayStartMin)[0].key } ?? ""
        let all = engine.allAttempts.filter { $0.app == id }
        let shown = Dictionary(grouping: all.filter { $0.dayKey >= oldest }, by: \.dayKey)
        let totals = HomeModel.totals(shown.values.flatMap { $0 })

        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                Text(limit.map { "최근 \($0)일 기록" } ?? "전체 기록").typo(14).foregroundStyle(Palette.fgSecondary)
                HStack {
                    stat("시도", totals.attempts); stat("참음", totals.gaveUp); stat("연 횟수", totals.opened)
                }
                .padding(.vertical, 14).background(Palette.gray50, in: .rect(cornerRadius: 16)).padding(.vertical, 12)
                if shown.isEmpty {
                    Text("아직 기록이 없어요. 이 앱을 열면 여기에 쌓여요.").foregroundStyle(Palette.fgSecondary).padding(.vertical, 24)
                }
                ForEach(shown.keys.sorted(by: >), id: \.self) { day in
                    let list = shown[day]!.sorted { $0.startedAt > $1.startedAt }
                    let t = HomeModel.totals(list)
                    HStack {
                        Text(Self.dayLabel(day)).typo(16, .bold)
                        Spacer()
                        Text("연 횟수 \(t.opened)번, 참음 \(t.gaveUp)번").typo(13).foregroundStyle(Palette.fgTertiary)
                    }
                    .padding(.top, 18).padding(.bottom, 6)
                    ForEach(list) { a in
                        HStack {
                            Text(a.startedAt.formatted(.dateTime.hour().minute().locale(Locale(identifier: "ko_KR")))).foregroundStyle(Palette.fgSecondary)
                            Spacer()
                            Text(Self.label(a.outcome)).foregroundStyle(a.outcome == .gaveUp ? Palette.skyText : Palette.fg)
                        }
                        .typo(14).padding(.vertical, 6)
                    }
                }
                if all.contains(where: { $0.dayKey < oldest }) {
                    UiCallout(title: "더 지난 기록은 잠겨 있어요", text: "지우지 않고 보관하고 있어요.", icon: "lock").padding(.top, 20)
                }
            }
            .padding(.vertical, 16).pageMargin().readable()
        }
        .background(.white)
        .navigationTitle(engine.app(id)?.label ?? "").navigationBarTitleDisplayMode(.inline)
    }

    private func stat(_ label: String, _ n: Int) -> some View {
        VStack(spacing: 2) {
            Text(label).typo(13).foregroundStyle(Palette.fgTertiary)
            Text("\(n)번").typo(20, .bold)
        }
        .frame(maxWidth: .infinity)
    }

    private static func dayLabel(_ key: String) -> String {
        guard let date = try? Date(key, strategy: .iso8601.year().month().day()) else { return key }
        var style = Date.FormatStyle.dateTime.month().day().weekday().locale(Locale(identifier: "ko_KR"))
        style.timeZone = .gmt
        return date.formatted(style)
    }

    private static func label(_ o: Outcome) -> String {
        switch o {
        case .gaveUp: "참았어요"
        case .passed: "멈칫 후 열었어요"
        case .freeOpen: "그냥 열었어요"
        case .emergency: "급한 일로 열었어요"
        case .pausedOpen: "쉬는 중에 열었어요"
        case .unlockedOpen: "허락받은 동안 열었어요"
        case .outsideWindow: "시간대 밖에 열었어요"
        case .left: "멈칫 화면에서 나갔어요"
        case .pending: "기록"
        }
    }
}
