import SwiftUI
import WellbeingCore

struct SleepView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            Section { LastNightSummary() } header: { Text("Last night") }
            if let s = SleepStatistics(model.nights(30)) {
                Section {
                    MetricRow(items: [
                        Metric(title: "Average bedtime", value: clock(s.averageBedMinute)),
                        Metric(title: "Average wake-up", value: clock(s.averageWakeMinute)),
                    ])
                    MetricRow(items: [
                        Metric(title: "Bedtime varies by", value: minutes(s.bedVariation)),
                        Metric(title: "Wake-up varies by", value: minutes(s.wakeVariation)),
                    ])
                    if s.nights >= 2 { SleepTrend(nights: model.nights(14).reversed()).padding(.vertical, 8) }
                } header: {
                    Text("Last 30 days")
                } footer: {
                    Text("Based on \(s.nights) nights.")
                }
            }
            Section {
                SleepCalendar()
            } header: {
                Text("History")
            } footer: {
                Text("Estimates are based on when your iPhone moved. They are not medical measurements.")
            }
        }
        .refreshable { await model.refresh() }
    }

    private func clock(_ minute: Int?) -> String { minute.map(Format.time(minuteOfDay:)) ?? "—" }
    private func minutes(_ value: Int?) -> String { value.map { Format.duration(Millis($0) * minuteMs) } ?? "—" }
}
