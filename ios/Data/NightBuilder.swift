import Foundation
import WellbeingCore

/// Turns stored movement into nights, oldest first, so each night learns from those before it.
struct NightBuilder {
    private static let maxNights = 180
    private static let historyLength = 28

    let store: ActivityStore
    let calendar: Calendar

    func recentRecords(now: Date) async throws -> [SleepRecord] {
        let snapshot = try await store.snapshot()
        return Self.records(snapshot, calendar: calendar, now: now)
    }

    static func records(_ data: StoreSnapshot, calendar: Calendar, now: Date) -> [SleepRecord] {
        let today = Day(containing: now, calendar: calendar)
        let firstMonitored = data.coverage.first.map { Day(containing: Date(millis: $0.start), calendar: calendar) }
        guard let first = [firstMonitored, data.corrections.keys.min()].compactMap({ $0 }).min() else { return [] }
        var day = max(first, today.adding(-maxNights, calendar: calendar))
        let usage = MotionAnalyzer.usage(periods(data, now: now.millis))

        var history: [HistoryNight] = []
        var out: [SleepRecord] = []
        while day <= today {
            let range = SleepEstimator.requiredRange(day, calendar)
            let result = SleepEstimator.estimate(
                SleepInput(
                    night: day, calendar: calendar, now: now.millis, source: .motion, coverage: data.coverage,
                    usage: usage.filter { $0.range.overlaps(range) }, history: history.suffix(historyLength)))
            let record = SleepRecord(day: day, result: result, correction: data.corrections[day])
            if let night = record.night(calendar), record.correction != nil || record.estimate?.confidence != .low {
                let weight = record.correction != nil ? 2 : 1
                history.append(HistoryNight(bedMinute: night.bedMinute, wakeMinute: night.wakeMinute, weight: weight))
            }
            out.append(record)
            day = day.adding(1, calendar: calendar)
        }
        return out.reversed()
    }

    /// Movement within monitored time. A state must not be assumed to last through a gap.
    static func periods(_ data: StoreSnapshot, now: Millis) -> [MotionPeriod] {
        data.coverage.flatMap { covered in
            MotionAnalyzer.periods(
                data.samples.filter { $0.timestamp >= covered.start && $0.timestamp < covered.end },
                now: min(now, covered.end))
        }
    }
}
