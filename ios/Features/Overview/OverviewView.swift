import SwiftUI
import WellbeingCore

struct OverviewView: View {
    @EnvironmentObject private var model: AppModel
    @State private var showsSettings = false

    var body: some View {
        List {
            Section { LastNightSummary() } header: { Text("Last night") }
            if let statistics = SleepStatistics(model.nights(7)) {
                Section {
                    MetricRow(items: [
                        Metric(title: "Consistency", value: statistics.consistency.map { "\($0)%" } ?? "—"),
                        Metric(
                            title: "Average sleep", value: Format.duration(statistics.averageDuration),
                            spoken: Format.spokenDuration(statistics.averageDuration)),
                    ])
                } header: {
                    Text("Last 7 days")
                } footer: {
                    if statistics.consistency == nil { Text("Consistency appears after three nights.") }
                }
            }
            Section { ScreenTimeSection(kind: .today, height: 300) } header: { Text("Today") }
        }
        .toolbar {
            Button { showsSettings = true } label: { Label("Settings and privacy", systemImage: "gearshape") }
        }
        .sheet(isPresented: $showsSettings) { SettingsView() }
        .refreshable { await model.refresh() }
    }
}

/// The most recent night, in every state it can be in.
struct LastNightSummary: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        switch model.phase {
        case .loading:
            HStack(spacing: 12) {
                ProgressView()
                Text("Reading your movement history").foregroundColor(.secondary)
            }
        case .failed:
            Notice(
                symbol: "exclamationmark.triangle", title: "Could not open your data",
                message: "Your data has not been changed. Try again, and restart your iPhone if this continues.",
                actionTitle: "Try again", action: { Task { await model.refresh() } })
        case .ready:
            if let latest = model.latest {
                NavigationLink { NightView(day: latest.day) } label: { NightSummary(record: latest) }
                if model.motionAccess == .denied { access }
            } else {
                access
            }
        }
    }

    @ViewBuilder private var access: some View {
        switch model.motionAccess {
        case .notDetermined:
            Notice(
                symbol: "bed.double", title: "Find out when you sleep",
                message:
                    "Your iPhone remembers the last seven days of its own movement. From the long quiet periods, this app estimates when you slept. Nothing leaves your iPhone.",
                actionTitle: "Allow movement history", action: { Task { await model.enableMotion() } })
        case .denied:
            Notice(
                symbol: "bed.double", title: "Movement history is off",
                message: "Without it, sleep cannot be estimated. You can still enter nights yourself.",
                actionTitle: "Open Settings", action: { openSettings() })
        case .unavailable:
            Notice(
                symbol: "bed.double", title: "Not available on this device",
                message: "This device does not record its movement, so sleep cannot be estimated. You can still enter nights yourself.")
        case .authorized:
            Notice(
                symbol: "clock", title: "No movement recorded yet",
                message: "Carry your iPhone as usual and check again tomorrow.")
        }
    }
}

struct NightSummary: View {
    let record: SleepRecord

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let times = record.times, let duration = record.duration {
                Text(Format.duration(duration))
                    .font(.system(.largeTitle, design: .rounded).weight(.semibold))
                    .accessibilityLabel(Text("Slept about \(Format.spokenDuration(duration))"))
                MetricRow(items: [
                    Metric(title: "Probable bedtime", value: Format.time(times.start)),
                    Metric(title: "Probable wake-up", value: Format.time(times.end)),
                ])
            } else if case .insufficient(let reason) = record.result {
                Text("No estimate").font(.title2.weight(.semibold))
                Text(reason.explanation).font(.subheadline).foregroundColor(.secondary)
            }
            ConfidenceLabel(record: record)
        }
        .padding(.vertical, 6)
    }
}
