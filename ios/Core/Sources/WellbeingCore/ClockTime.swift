import Foundation

/// Arithmetic on minutes-of-day (0..<1440), where 23:50 and 00:10 are 20 minutes apart.
public enum ClockTime {
    public static let minutesPerDay = 1440

    public static func minuteOfDay(_ instant: Millis, _ calendar: Calendar) -> Int {
        let parts = calendar.dateComponents([.hour, .minute], from: Date(millis: instant))
        return (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
    }

    public static func normalise(_ minute: Int) -> Int {
        let r = minute % minutesPerDay
        return r < 0 ? r + minutesPerDay : r
    }

    /// Shortest signed distance, in -720...719. Positive means later.
    public static func signedDifference(from: Int, to: Int) -> Int { normalise(to - from + 720) - 720 }

    public static func distance(_ a: Int, _ b: Int) -> Int { abs(signedDifference(from: a, to: b)) }

    /// The midpoint of a period that starts at `start` and runs forward to `end`.
    public static func midpoint(_ start: Int, _ end: Int) -> Int { normalise(start + normalise(end - start) / 2) }

    public static func mean(_ minutes: [Int]) -> Int? {
        guard !minutes.isEmpty else { return nil }
        let toRadians = 2 * Double.pi / Double(minutesPerDay)
        let x = minutes.reduce(0.0) { $0 + cos(Double($1) * toRadians) }
        let y = minutes.reduce(0.0) { $0 + sin(Double($1) * toRadians) }
        // Times spread evenly around the clock have no meaningful average.
        if abs(x) < 1e-6 && abs(y) < 1e-6 { return nil }
        return normalise(roundHalfUp(atan2(y, x) / toRadians))
    }

    /// The member with the smallest weighted distance to all others. Unlike a mean, one very unusual
    /// night cannot drag it away from the usual schedule. Ties resolve to the earliest in the list.
    public static func medoid(_ weighted: [(minute: Int, weight: Int)]) -> Int? {
        var best: (minute: Int, cost: Int)?
        for candidate in weighted {
            let cost = weighted.reduce(0) { $0 + distance(candidate.minute, $1.minute) * $1.weight }
            if best == nil || cost < best!.cost { best = (candidate.minute, cost) }
        }
        return best?.minute
    }
}

/// Rounds halves towards positive infinity, so the Kotlin and Swift engines agree exactly.
func roundHalfUp(_ value: Double) -> Int { Int((value + 0.5).rounded(.down)) }
