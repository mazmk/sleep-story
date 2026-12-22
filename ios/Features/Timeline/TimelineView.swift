import SwiftUI
import WellbeingCore

struct TimelineView: View {
    @EnvironmentObject private var model: AppModel
    @State private var date = Date()
    @State private var periods: [MotionPeriod] = []
    @State private var coverage: [TimeRange] = []

    private var day: Day { Day(containing: date, calendar: model.calendar) }

    private var bounds: TimeRange {
        let start = day.at(hour: 0, calendar: model.calendar).millis
        let end = day.adding(1, calendar: model.calendar).at(hour: 0, calendar: model.calendar).millis
        return TimeRange(start, max(start, min(end, Date().millis)))
    }

    /// Both the night that ended today and the one that began.
    private var sleep: [TimeRange] {
        model.records.compactMap(\.times).compactMap { $0.clipped(to: bounds) }
    }

    var body: some View {
        List {
            Section { DayPicker(date: $date) }
            Section {
                MovementList(periods: periods, sleep: nil)
                ForEach(sleep, id: \.self) { range in
                    Label {
                        Text("Probably asleep, \(Format.time(range.start)) to \(Format.time(range.end))")
                    } icon: {
                        Image(systemName: "bed.double").foregroundColor(.indigo)
                    }
                }
                if !coverage.contains(where: { $0.overlaps(bounds) }) {
                    Text("Movement was not recorded on this day. iOS keeps seven days, so open this app at least once a week.")
                        .font(.footnote).foregroundColor(.secondary)
                }
            } header: {
                Text("Movement")
            } footer: {
                Text("Movement is reported by iOS. Sleep is inferred.")
            }
            Section { ScreenTimeSection(kind: .hours, date: date) } header: { Text("Screen use by hour") }
        }
        .task(id: TaskKey(day: day, records: model.records.count)) {
            coverage = await model.coverage()
            let bounds = bounds
            periods = await model.periods(in: bounds).compactMap { period in
                period.range.clipped(to: bounds).map { MotionPeriod(range: $0, state: period.state) }
            }
        }
    }

    private struct TaskKey: Hashable {
        let day: Day
        let records: Int
    }
}

struct MovementList: View {
    let periods: [MotionPeriod]
    let sleep: TimeRange?

    var body: some View {
        if periods.isEmpty { Text("No movement recorded").foregroundColor(.secondary) }
        ForEach(periods.filter { $0.range.duration >= minuteMs || $0.state != .stationary }, id: \.self) { period in
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Image(systemName: symbol(period)).frame(width: 24)
                    .foregroundColor(period.state == .stationary ? .secondary : .accentColor)
                VStack(alignment: .leading) {
                    Text(title(period))
                    Text("\(Format.time(period.range.start)) – \(Format.time(period.range.end))")
                        .font(.footnote).foregroundColor(.secondary)
                }
                Spacer()
                Text(Format.duration(period.range.duration)).font(.footnote).foregroundColor(.secondary)
            }
            .accessibilityElement(children: .combine)
        }
    }

    private func title(_ period: MotionPeriod) -> LocalizedStringKey {
        switch period.state {
        case .stationary: return sleep.map(period.range.overlaps) == true ? "Still, probably asleep" : "Still"
        case .unclassified: return "Moved briefly"
        case .walking: return "Walking"
        case .running: return "Running"
        case .cycling: return "Cycling"
        case .automotive: return "In a vehicle"
        }
    }

    private func symbol(_ period: MotionPeriod) -> String {
        switch period.state {
        case .stationary: return "minus"
        case .unclassified: return "iphone"
        case .walking: return "figure.walk"
        case .running: return "hare"
        case .cycling: return "bicycle"
        case .automotive: return "car"
        }
    }
}
