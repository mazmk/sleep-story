import Foundation

/// A night with known times: estimated, or confirmed by the user.
public struct SleepNight: Hashable, Sendable {
    public let date: Day
    public let bedMinute: Int
    public let wakeMinute: Int
    public let sleepDuration: Millis

    public init(date: Day, bedMinute: Int, wakeMinute: Int, sleepDuration: Millis) {
        self.date = date
        self.bedMinute = bedMinute
        self.wakeMinute = wakeMinute
        self.sleepDuration = sleepDuration
    }
}

public enum Regularity: Sendable { case regular, variable, irregular }

public struct SleepStatistics: Hashable, Sendable {
    public static let minNights = 3

    public let nights: Int
    public let averageBedMinute: Int?
    public let averageWakeMinute: Int?
    public let averageDuration: Millis
    /// Average distance from the average bedtime, in minutes.
    public let bedVariation: Int?
    public let wakeVariation: Int?
    /// 0...100, or nil with fewer than three nights.
    public let consistency: Int?

    public var regularity: Regularity? {
        consistency.map { $0 >= 70 ? .regular : $0 >= 40 ? .variable : .irregular }
    }

    public init?(_ nights: [SleepNight]) {
        guard !nights.isEmpty else { return nil }
        let bed = ClockTime.mean(nights.map(\.bedMinute))
        let wake = ClockTime.mean(nights.map(\.wakeMinute))
        let bedVariation = bed.map { Self.variation(nights.map(\.bedMinute), $0) }
        let wakeVariation = wake.map { Self.variation(nights.map(\.wakeMinute), $0) }
        self.nights = nights.count
        averageBedMinute = bed
        averageWakeMinute = wake
        averageDuration = nights.reduce(0) { $0 + $1.sleepDuration } / Millis(nights.count)
        self.bedVariation = bedVariation
        self.wakeVariation = wakeVariation
        if nights.count < Self.minNights {
            consistency = nil
        } else if let b = bedVariation, let w = wakeVariation {
            // 15 minutes of variation is as regular as people get; two hours is no schedule.
            consistency = min(100, max(0, roundHalfUp(100 * (1 - (Double(b + w) / 2 - 15) / 105))))
        } else {
            consistency = 0
        }
    }

    /// Minutes by which the average bedtime moved between two periods. Positive means later.
    public static func bedtimeShift(earlier: [SleepNight], recent: [SleepNight]) -> Int? {
        guard earlier.count >= minNights, recent.count >= minNights,
            let from = ClockTime.mean(earlier.map(\.bedMinute)), let to = ClockTime.mean(recent.map(\.bedMinute))
        else { return nil }
        return ClockTime.signedDifference(from: from, to: to)
    }

    private static func variation(_ minutes: [Int], _ mean: Int) -> Int {
        roundHalfUp(Double(minutes.reduce(0) { $0 + ClockTime.distance($1, mean) }) / Double(minutes.count))
    }
}
