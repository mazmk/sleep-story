import Foundation

/// Epoch milliseconds. Integers keep this engine and the Kotlin one identical.
public typealias Millis = Int64

public let minuteMs: Millis = 60_000
public let hourMs: Millis = 60 * minuteMs

extension Date {
    public init(millis: Millis) { self.init(timeIntervalSince1970: Double(millis) / 1000) }
    public var millis: Millis { Millis((timeIntervalSince1970 * 1000).rounded()) }
}

/// Half-open time range `[start, end)`.
public struct TimeRange: Hashable, Codable, Sendable {
    public let start: Millis
    public let end: Millis

    public init(_ start: Millis, _ end: Millis) {
        precondition(end >= start, "Range ends before it starts")
        self.start = start
        self.end = end
    }

    public var duration: Millis { end - start }

    public func overlaps(_ other: TimeRange) -> Bool { start < other.end && other.start < end }

    public func contains(_ instant: Millis) -> Bool { instant >= start && instant < end }

    /// The part inside `bounds`, or nil when nothing of non-zero length remains.
    public func clipped(to bounds: TimeRange) -> TimeRange? {
        let s = max(start, bounds.start)
        let e = min(end, bounds.end)
        return e > s ? TimeRange(s, e) : nil
    }
}

extension Sequence where Element == TimeRange {
    /// Sorts and joins overlapping or touching ranges.
    public func merged() -> [TimeRange] {
        var out: [TimeRange] = []
        for next in sorted(by: { $0.start < $1.start }) {
            if let last = out.last, next.start <= last.end {
                out[out.count - 1] = TimeRange(last.start, Swift.max(last.end, next.end))
            } else {
                out.append(next)
            }
        }
        return out
    }
}
