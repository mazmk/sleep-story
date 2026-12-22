import SwiftUI
import WellbeingCore

struct InsightsView: View {
    @EnvironmentObject private var model: AppModel
    @State private var length = 7

    var body: some View {
        List {
            Section {
                Picker("Period", selection: $length) {
                    Text("Week").tag(7)
                    Text("Month").tag(30)
                }
                .pickerStyle(.segmented)
            }
            Section {
                let sentences = observations
                if sentences.isEmpty {
                    Text("Observations appear after three nights.").foregroundColor(.secondary)
                }
                ForEach(sentences, id: \.self) { Text($0) }
            } header: {
                Text("Your sleep")
            }
            Section { ScreenTimeSection(kind: .week, height: 420) } header: { Text("Screen time, last 7 days") }
            Section {
                ScreenTimeSection(kind: .lastNight, height: 180)
            } header: {
                Text("Second opinion on last night")
            } footer: {
                Text("Worked out from hourly screen use instead of movement. Apple keeps this result sealed, so it cannot be combined with the estimate above.")
            }
        }
    }

    private var observations: [String] {
        let nights = model.nights(length)
        guard let s = SleepStatistics(nights), let regularity = s.regularity else { return [] }
        var out = [String(localized: "You slept about \(Format.duration(s.averageDuration)) a night.")]
        if let bed = s.averageBedMinute, let wake = s.averageWakeMinute {
            out.append(
                String(localized: "You usually went to sleep around \(Format.time(minuteOfDay: bed)) and woke up around \(Format.time(minuteOfDay: wake))."))
        }
        switch regularity {
        case .regular: out.append(String(localized: "Your schedule has been regular."))
        case .variable: out.append(String(localized: "Your schedule has varied somewhat."))
        case .irregular: out.append(String(localized: "Your schedule has been irregular."))
        }
        let both = model.nights(length * 2)
        if let shift = SleepStatistics.bedtimeShift(earlier: Array(both.dropFirst(length)), recent: Array(both.prefix(length))),
            abs(shift) >= 20
        {
            let amount = Format.duration(Millis(abs(shift)) * minuteMs)
            out.append(
                shift > 0
                    ? String(localized: "Your bedtime moved \(amount) later than in the period before.")
                    : String(localized: "Your bedtime moved \(amount) earlier than in the period before."))
        }
        return out
    }
}
