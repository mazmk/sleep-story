import Foundation
import WellbeingCore

/// One night as the user sees it. A correction by the user always wins over an estimate.
struct SleepRecord: Identifiable, Hashable {
    let day: Day
    let result: SleepResult
    let correction: TimeRange?

    var id: Day { day }

    var estimate: SleepEstimate? {
        if case .estimated(let estimate) = result { return estimate }
        return nil
    }

    var times: TimeRange? { correction ?? estimate.map { TimeRange($0.bedtime, $0.wakeTime) } }

    var duration: Millis? { correction?.duration ?? estimate?.sleepDuration }

    /// For averages and learning. Nil for a mere guess, which would distort both.
    func night(_ calendar: Calendar) -> SleepNight? {
        guard let times, let duration, correction != nil || estimate?.confidence != .low else { return nil }
        return SleepNight(
            date: day,
            bedMinute: ClockTime.minuteOfDay(times.start, calendar),
            wakeMinute: ClockTime.minuteOfDay(times.end, calendar),
            sleepDuration: duration
        )
    }
}

@MainActor
final class AppModel: ObservableObject {
    enum Phase: Equatable {
        case loading
        case ready
        case failed
    }

    @Published private(set) var phase: Phase = .loading
    @Published private(set) var motionAccess: MotionAccess
    /// Newest first. Nights before monitoring began are absent.
    @Published private(set) var records: [SleepRecord] = []

    private let motion: MotionHistory
    private var store: ActivityStore?

    init(motion: MotionHistory = MotionHistory()) {
        self.motion = motion
        motionAccess = motion.access
    }

    var calendar: Calendar { .autoupdatingCurrent }

    var latest: SleepRecord? { records.first }

    func nights(_ limit: Int) -> [SleepNight] {
        records.prefix(limit).compactMap { $0.night(calendar) }
    }

    /// Shows the system prompt the first time. Call only from an explicit user action.
    func enableMotion() async {
        await refresh(mayPrompt: true)
    }

    func refresh() async {
        await refresh(mayPrompt: false)
    }

    private func refresh(mayPrompt: Bool) async {
        do {
            let store = try await openStore()
            if motion.access == .authorized || (mayPrompt && motion.access == .notDetermined) {
                try await sync(into: store)
            }
            motionAccess = motion.access
            records = try await NightBuilder(store: store, calendar: calendar).recentRecords(now: Date())
            phase = .ready
        } catch {
            motionAccess = motion.access
            phase = .failed
        }
    }

    func save(_ range: TimeRange, for day: Day) async {
        await change { try await $0.saveCorrection(range, for: day) }
    }

    func removeCorrection(for day: Day) async {
        await change { try await $0.saveCorrection(nil, for: day) }
    }

    func deleteEverything() async {
        await change { try await $0.deleteEverything() }
    }

    func periods(in range: TimeRange) async -> [MotionPeriod] {
        guard let store else { return [] }
        let snapshot = try? await store.snapshot(in: range)
        return snapshot.map { NightBuilder.periods($0, now: min(range.end, Date().millis)) } ?? []
    }

    func coverage() async -> [TimeRange] {
        guard let store else { return [] }
        return (try? await store.coverage()) ?? []
    }

    func export() async -> ExportDocument? {
        guard let store else { return nil }
        return try? await ExportDocument(store.exportData(records: records))
    }

    private func change(_ action: (ActivityStore) async throws -> Void) async {
        do {
            let store = try await openStore()
            try await action(store)
            records = try await NightBuilder(store: store, calendar: calendar).recentRecords(now: Date())
        } catch {
            phase = .failed
        }
    }

    private func openStore() async throws -> ActivityStore {
        if let store { return store }
        let opened = try await ActivityStore.open()
        store = opened
        return opened
    }

    /// Copies what CoreMotion remembers, at most seven days, into our own history.
    private func sync(into store: ActivityStore) async throws {
        let now = Date()
        let oldest = now.addingTimeInterval(-7 * 24 * 3600)
        let known = try await store.coverage().last?.end
        let start = max(oldest, known.map { Date(millis: $0 - hourMs) } ?? oldest)
        let samples = try await motion.samples(from: start, to: now)
        guard let first = samples.first else { return }
        // CoreMotion does not say when its own records begin, so trust only what it returned.
        let covered = TimeRange(known.map { $0 >= start.millis ? $0 : first.timestamp } ?? first.timestamp, now.millis)
        try await store.add(samples, covering: covered)
    }
}
