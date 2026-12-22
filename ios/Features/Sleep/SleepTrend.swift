import Charts
import SwiftUI
import WellbeingCore

/// Sleep per night, oldest first.
struct SleepTrend: View {
    let nights: [SleepNight]

    var body: some View {
        if #available(iOS 16, *) {
            Chart(nights, id: \.date) { night in
                BarMark(
                    x: .value("Night", night.date.at(hour: 12, calendar: .autoupdatingCurrent), unit: .day),
                    y: .value("Hours", Double(night.sleepDuration) / Double(hourMs))
                )
                .cornerRadius(3)
                .accessibilityLabel(Text(Format.day(night.date)))
                .accessibilityValue(Text(Format.spokenDuration(night.sleepDuration)))
            }
            .chartYAxisLabel("Hours")
            .frame(height: 160)
        } else {
            // Swift Charts needs iOS 16. A plain list says the same thing.
            ForEach(nights.suffix(7).reversed(), id: \.date) { night in
                HStack {
                    Text(Format.day(night.date))
                    Spacer()
                    Text(Format.duration(night.sleepDuration)).foregroundColor(.secondary)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}
