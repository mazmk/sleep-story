import Foundation

/// One hour of a Screen Time report: the finest detail Apple provides.
public struct HourlyUsage: Hashable, Sendable {
    public let hour: TimeRange
    public let total: Millis
    public let firstPickup: Millis?
    public let longestSession: TimeRange?

    public init(hour: TimeRange, total: Millis, firstPickup: Millis?, longestSession: TimeRange?) {
        self.hour = hour
        self.total = total
        self.firstPickup = firstPickup
        self.longestSession = longestSession
    }

    /// The part of the hour that must contain the use we were told about. The true end of use can
    /// be later, which is why estimates from this source never reach high confidence.
    var activePart: TimeRange? {
        guard total > 0 else { return nil }
        let known = [firstPickup, longestSession?.start].compactMap { $0 }.filter { $0 < hour.end }
        let start = max(hour.start, known.min() ?? hour.start)
        let end = min(hour.end, max(start + total, longestSession?.end ?? 0))
        return end > start ? TimeRange(start, end) : nil
    }

    public static func usage(_ hours: [HourlyUsage]) -> [UsagePeriod] {
        hours.compactMap { hour in
            // Under a minute in an hour is as likely a notification as a person.
            hour.activePart.map { UsagePeriod($0, strong: hour.total >= minuteMs) }
        }
    }
}
