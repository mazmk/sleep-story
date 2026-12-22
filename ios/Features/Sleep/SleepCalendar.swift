import SwiftUI
import WellbeingCore

/// One month of nights. Every past date opens, so nights can also be entered by hand.
struct SleepCalendar: View {
    @EnvironmentObject private var model: AppModel
    @State private var month = Date()
    @State private var selected: Day?

    private var calendar: Calendar { model.calendar }

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                step("Previous month", "chevron.left", -1)
                Spacer()
                Text(month.formatted(.dateTime.month(.wide).year())).font(.headline)
                Spacer()
                step("Next month", "chevron.right", 1)
                    .disabled(calendar.isDate(month, equalTo: Date(), toGranularity: .month))
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 2), count: 7), spacing: 4) {
                ForEach(0..<7, id: \.self) { i in
                    Text(calendar.veryShortWeekdaySymbols[(i + calendar.firstWeekday - 1) % 7])
                        .font(.caption2).foregroundColor(.secondary).accessibilityHidden(true)
                }
                ForEach(0..<leadingBlanks, id: \.self) { i in Color.clear.id("blank\(i)").accessibilityHidden(true) }
                ForEach(days, id: \.self) { day in cell(day) }
            }
        }
        .buttonStyle(.borderless)
        .background(
            NavigationLink(isActive: Binding(get: { selected != nil }, set: { if !$0 { selected = nil } })) {
                if let selected { NightView(day: selected) }
            } label: {
                EmptyView()
            }
            .hidden()
        )
    }

    private func step(_ label: LocalizedStringKey, _ symbol: String, _ months: Int) -> some View {
        Button {
            month = calendar.date(byAdding: .month, value: months, to: month) ?? month
        } label: {
            Image(systemName: symbol).frame(width: 44, height: 44)
        }
        .accessibilityLabel(Text(label))
    }

    private func cell(_ day: Day) -> some View {
        let record = model.records.first { $0.day == day }
        let duration = record?.duration
        return Button {
            selected = day
        } label: {
            VStack(spacing: 2) {
                Text("\(day.day)").font(.callout)
                Text(duration.map { String(format: "%.1f", Double($0) / Double(hourMs)) } ?? "–")
                    .font(.caption2).foregroundColor(duration == nil ? .secondary : .accentColor)
            }
            .frame(maxWidth: .infinity, minHeight: 44)
            .contentShape(Rectangle())
        }
        .disabled(day > Day(containing: Date(), calendar: calendar))
        .accessibilityLabel(Text(Format.day(day)))
        .accessibilityValue(Text(duration.map(Format.spokenDuration) ?? "No estimate"))
    }

    private var start: Date { calendar.dateInterval(of: .month, for: month)?.start ?? month }

    private var leadingBlanks: Int { (calendar.component(.weekday, from: start) - calendar.firstWeekday + 7) % 7 }

    private var days: [Day] {
        let first = Day(containing: start, calendar: calendar)
        let count = calendar.range(of: .day, in: .month, for: start)?.count ?? 0
        return (0..<count).map { Day(year: first.year, month: first.month, day: 1 + $0) }
    }
}
