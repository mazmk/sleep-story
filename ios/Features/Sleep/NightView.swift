import SwiftUI
import WellbeingCore

struct NightView: View {
    let day: Day
    @EnvironmentObject private var model: AppModel
    @State private var periods: [MotionPeriod] = []
    @State private var isEditing = false

    private var record: SleepRecord? { model.records.first { $0.day == day } }

    var body: some View {
        List {
            Section {
                if let record {
                    NightSummary(record: record)
                } else {
                    Text("There are no records for this night.").foregroundColor(.secondary)
                }
                Button(record?.times == nil ? "Enter this night" : "Correct the times") { isEditing = true }
                if record?.correction != nil {
                    Button("Use the estimate instead", role: .destructive) { Task { await model.removeCorrection(for: day) } }
                }
            }
            if let estimate = record?.estimate {
                Section {
                    ForEach(estimate.factors, id: \.code) { factor in
                        HStack(alignment: .firstTextBaseline) {
                            Text(factor.code.explanation)
                            Spacer()
                            Text(factor.points.formatted(.number.sign(strategy: .always(includingZero: false))))
                                .monospacedDigit().foregroundColor(.secondary)
                        }
                        .accessibilityElement(children: .combine)
                    }
                } header: {
                    Text("Why this estimate")
                } footer: {
                    Text("Score \(estimate.score) of 100. 75 is high confidence, 50 is medium and 30 is low.")
                }
                Section {
                    MetricRow(items: [
                        Metric(title: "Longest quiet period", value: Format.duration(estimate.longestInactivity.duration)),
                        Metric(title: "Interruptions", value: "\(estimate.interruptions.count)"),
                    ])
                }
            }
            Section { MovementList(periods: periods, sleep: record?.times) } header: { Text("Movement that night") }
        }
        .navigationTitle(Text(Format.day(day)))
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $isEditing) { NightEditor(day: day, current: record?.times) }
        .task(id: record) {
            let window = SleepEstimator.window(day, model.calendar)
            let shown = record?.times.map { TimeRange($0.start - 2 * hourMs, $0.end + 2 * hourMs) } ?? window
            periods = await model.periods(in: shown).compactMap { period in
                period.range.clipped(to: shown).map { MotionPeriod(range: $0, state: period.state) }
            }
        }
    }
}

struct NightEditor: View {
    let day: Day
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var bedtime: Date
    @State private var wakeTime: Date

    init(day: Day, current: TimeRange?) {
        self.day = day
        let calendar = Calendar.autoupdatingCurrent
        let evening = day.adding(-1, calendar: calendar).at(hour: 23, calendar: calendar)
        _bedtime = State(initialValue: current.map { Date(millis: $0.start) } ?? evening)
        _wakeTime = State(initialValue: current.map { Date(millis: $0.end) } ?? day.at(hour: 7, calendar: calendar))
    }

    private var isValid: Bool {
        let length = wakeTime.timeIntervalSince(bedtime)
        return length >= 15 * 60 && length <= 20 * 3600 && wakeTime <= Date()
    }

    var body: some View {
        AdaptiveNavigation {
            Form {
                Section {
                    DatePicker("Went to sleep", selection: $bedtime)
                    DatePicker("Woke up", selection: $wakeTime)
                } footer: {
                    if isValid {
                        Text("Your times replace the estimate and help later nights match your schedule.")
                    } else {
                        Text("Waking up must be in the past, and between 15 minutes and 20 hours after going to sleep.")
                    }
                }
            }
            .navigationTitle(Text(Format.day(day)))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let range = TimeRange(bedtime.millis, wakeTime.millis)
                        Task {
                            await model.save(range, for: day)
                            dismiss()
                        }
                    }
                    .disabled(!isValid)
                }
            }
        }
    }
}
