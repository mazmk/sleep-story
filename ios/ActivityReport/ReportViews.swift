import Charts
import FamilyControls
import SwiftUI
import WellbeingCore

struct TodayReport: View {
    let day: ReportedDay

    var body: some View {
        if day.total == 0 {
            NoUse()
        } else {
            VStack(alignment: .leading, spacing: 14) {
                Figure(title: "Screen time", value: Format.duration(day.total), spoken: Format.spokenDuration(day.total))
                HStack(alignment: .top) {
                    Figure(title: "Pickups", value: "\(day.pickups)", isSmall: true)
                    if let first = day.firstPickup { Figure(title: "First pickup", value: Format.time(first), isSmall: true) }
                    if let longest = day.longestSession {
                        Figure(title: "Longest session", value: Format.duration(longest.duration), isSmall: true)
                    }
                }
                ForEach(day.apps.prefix(3)) { AppRow(app: $0, showsDetail: false) }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

struct AppsReport: View {
    let day: ReportedDay

    var body: some View {
        if day.apps.isEmpty {
            NoUse()
        } else {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    ForEach(day.apps) { AppRow(app: $0, showsDetail: true) }
                }
            }
        }
    }
}

struct HoursReport: View {
    let hours: [HourlyUsage]

    var body: some View {
        if hours.allSatisfy({ $0.total == 0 }) {
            NoUse()
        } else {
            Chart(hours, id: \.hour) { hour in
                BarMark(
                    x: .value("Hour", Date(millis: hour.hour.start), unit: .hour),
                    y: .value("Minutes", Double(hour.total) / Double(minuteMs))
                )
                .accessibilityLabel(Text(Format.time(hour.hour.start)))
                .accessibilityValue(Text(Format.spokenDuration(hour.total)))
            }
            .chartYAxisLabel("Minutes")
        }
    }
}

struct WeekReport: View {
    let week: ReportedWeek

    var body: some View {
        if let average = week.average {
            VStack(alignment: .leading, spacing: 14) {
                Figure(title: "Daily average", value: Format.duration(average), spoken: Format.spokenDuration(average))
                Chart(week.bars) { bar in
                    BarMark(
                        x: .value("Day", bar.date, unit: .day),
                        y: .value("Hours", Double(bar.total) / Double(hourMs))
                    )
                    .cornerRadius(3)
                    .accessibilityValue(Text(Format.spokenDuration(bar.total)))
                }
                .chartYAxisLabel("Hours")
                .frame(height: 160)
                ForEach(week.apps.prefix(3)) { AppRow(app: $0, showsDetail: false) }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        } else {
            NoUse()
        }
    }
}

struct LastNightReport: View {
    let result: SleepResult

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            switch result {
            case .estimated(let estimate):
                Figure(
                    title: "Probable sleep", value: Format.duration(estimate.sleepDuration),
                    spoken: Format.spokenDuration(estimate.sleepDuration))
                HStack(alignment: .top) {
                    Figure(title: "Bedtime, about", value: Format.time(estimate.bedtime), isSmall: true)
                    Figure(title: "Wake-up, about", value: Format.time(estimate.wakeTime), isSmall: true)
                }
                Text(estimate.confidence == .low ? "Low confidence" : "Medium confidence")
                    .font(.footnote).foregroundStyle(.secondary)
            case .insufficient(.nightInProgress):
                Text("The night does not look finished yet.").foregroundStyle(.secondary)
            case .insufficient:
                Text("Hourly screen use does not show a clear night.").foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

private struct AppRow: View {
    let app: ReportedApp
    let showsDetail: Bool

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            VStack(alignment: .leading, spacing: 2) {
                if let token = app.token {
                    // Only Apple can draw another app's icon.
                    Label(token)
                } else {
                    Text(app.name)
                }
                if showsDetail {
                    Text("\(app.pickups) pickups, \(app.notifications) notifications")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
            Spacer()
            Text(Format.duration(app.total)).monospacedDigit().foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(app.name))
        .accessibilityValue(Text(Format.spokenDuration(app.total)))
    }
}

private struct Figure: View {
    let title: LocalizedStringKey
    let value: String
    var spoken: String?
    var isSmall = false

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).font(isSmall ? .title3.weight(.semibold) : .largeTitle.weight(.semibold)).monospacedDigit()
            Text(title).font(.footnote).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(title))
        .accessibilityValue(Text(spoken ?? value))
    }
}

private struct NoUse: View {
    var body: some View {
        Text("Screen Time has no use to show for this period.")
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}
