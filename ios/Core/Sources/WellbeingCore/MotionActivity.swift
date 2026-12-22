import Foundation

/// A change of state reported by CoreMotion. It lasts until the next sample.
public struct MotionSample: Hashable, Codable, Sendable {
    public enum State: Int16, Codable, Sendable {
        case stationary = 0
        /// CoreMotion saw a change but could not classify it, such as the phone being picked up.
        case unclassified = 1
        case walking = 2
        case running = 3
        case cycling = 4
        case automotive = 5
    }

    public let timestamp: Millis
    public let state: State

    public init(timestamp: Millis, state: State) {
        self.timestamp = timestamp
        self.state = state
    }
}

public struct MotionPeriod: Hashable, Sendable {
    public let range: TimeRange
    public let state: MotionSample.State

    public init(range: TimeRange, state: MotionSample.State) {
        self.range = range
        self.state = state
    }
}

public enum MotionAnalyzer {
    /// A state older than this without an update is stale. Sitting still, by contrast, can last hours.
    private static let maxMovement = 3 * hourMs

    /// Joins samples into periods. Stationary periods are included; the last one runs until `now`.
    public static func periods(_ samples: [MotionSample], now: Millis) -> [MotionPeriod] {
        let sorted = samples.filter { $0.timestamp < now }.sorted { $0.timestamp < $1.timestamp }
        var out: [MotionPeriod] = []
        for (i, sample) in sorted.enumerated() {
            var end = i + 1 < sorted.count ? sorted[i + 1].timestamp : now
            if sample.state != .stationary { end = min(end, sample.timestamp + maxMovement) }
            if end <= sample.timestamp { continue }
            if let last = out.last, last.state == sample.state, last.range.end == sample.timestamp {
                out[out.count - 1] = MotionPeriod(range: TimeRange(last.range.start, end), state: last.state)
            } else {
                out.append(MotionPeriod(range: TimeRange(sample.timestamp, end), state: sample.state))
            }
        }
        return out
    }

    /// Movement as the estimator needs it. Unclassified movement is weak: a nudge is not a wake-up.
    public static func usage(_ periods: [MotionPeriod]) -> [UsagePeriod] {
        periods.filter { $0.state != .stationary }.map { UsagePeriod($0.range, strong: $0.state != .unclassified) }
    }
}
