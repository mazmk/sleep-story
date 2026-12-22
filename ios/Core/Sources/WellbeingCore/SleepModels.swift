import Foundation

/// A calendar date without a time or time zone, written `yyyy-MM-dd`.
public struct Day: Hashable, Comparable, Codable, Sendable, CustomStringConvertible {
    public let year: Int
    public let month: Int
    public let day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public init(containing instant: Date, calendar: Calendar) {
        let c = calendar.dateComponents([.year, .month, .day], from: instant)
        self.init(year: c.year!, month: c.month!, day: c.day!)
    }

    public init?(_ text: String) {
        let parts = text.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        self.init(year: parts[0], month: parts[1], day: parts[2])
    }

    public var description: String { String(format: "%04d-%02d-%02d", year, month, day) }

    public func at(hour: Int, minute: Int = 0, calendar: Calendar) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour, minute: minute))!
    }

    public func adding(_ days: Int, calendar: Calendar) -> Day {
        // Noon exists on every date in every time zone; midnight does not.
        Day(containing: calendar.date(byAdding: .day, value: days, to: at(hour: 12, calendar: calendar))!, calendar: calendar)
    }

    public static func < (a: Day, b: Day) -> Bool { (a.year, a.month, a.day) < (b.year, b.month, b.day) }
}

/// What the activity was derived from. Weaker sources have a confidence ceiling.
public enum SignalSource: String, Codable, Sendable {
    /// Exact, OS-reported phone use (Android usage events).
    case phoneUse = "PHONE_USE"
    /// Movement of the phone (CoreMotion). A still phone is not necessarily an unused phone.
    case motion = "MOTION"
    /// Phone use known only per hour (Screen Time reports).
    case hourlyUse = "HOURLY_USE"

    var maxScore: Int {
        switch self {
        case .phoneUse: return 100
        case .motion: return 70
        case .hourlyUse: return 65
        }
    }
}

/// A period of activity. `strong` is false for something that may not involve a person at all.
public struct UsagePeriod: Hashable, Sendable {
    public let range: TimeRange
    public let strong: Bool

    public init(_ range: TimeRange, strong: Bool) {
        self.range = range
        self.strong = strong
    }
}

/// A past night, used to learn the usual schedule. User-confirmed nights carry more weight.
public struct HistoryNight: Hashable, Sendable {
    public let bedMinute: Int
    public let wakeMinute: Int
    public let weight: Int

    public init(bedMinute: Int, wakeMinute: Int, weight: Int = 1) {
        self.bedMinute = bedMinute
        self.wakeMinute = wakeMinute
        self.weight = weight
    }
}

public struct SleepInput {
    /// The date the user woke up on.
    public var night: Day
    public var calendar: Calendar
    public var now: Millis
    public var source: SignalSource
    public var hasScreenEvents: Bool
    /// When monitoring data exists at all. Outside this, silence means "unknown", not "inactive".
    public var coverage: [TimeRange]
    public var usage: [UsagePeriod]
    public var deviceOff: [TimeRange]
    public var clockChanges: [Millis]
    public var chargingSamples: [Millis]
    public var history: [HistoryNight]

    public init(
        night: Day, calendar: Calendar, now: Millis, source: SignalSource, hasScreenEvents: Bool = false,
        coverage: [TimeRange], usage: [UsagePeriod], deviceOff: [TimeRange] = [], clockChanges: [Millis] = [],
        chargingSamples: [Millis] = [], history: [HistoryNight] = []
    ) {
        self.night = night
        self.calendar = calendar
        self.now = now
        self.source = source
        self.hasScreenEvents = hasScreenEvents
        self.coverage = coverage
        self.usage = usage
        self.deviceOff = deviceOff
        self.clockChanges = clockChanges
        self.chargingSamples = chargingSamples
        self.history = history
    }
}

public enum Confidence: String, Codable, Sendable { case high = "HIGH", medium = "MEDIUM", low = "LOW" }

public enum InsufficientReason: String, Codable, Sendable {
    case noCoverage = "NO_COVERAGE"
    case partialCoverage = "PARTIAL_COVERAGE"
    case noActivity = "NO_ACTIVITY"
    case noLongInactivity = "NO_LONG_INACTIVITY"
    case tooLongInactive = "TOO_LONG_INACTIVE"
    case nightInProgress = "NIGHT_IN_PROGRESS"
    case weakEvidence = "WEAK_EVIDENCE"
}

/// One reason the score went up or down. The UI turns these into sentences.
public enum FactorCode: String, Codable, Sendable {
    case inactivityLength = "INACTIVITY_LENGTH"
    case continuousData = "CONTINUOUS_DATA"
    case limitedDataMargin = "LIMITED_DATA_MARGIN"
    case screenEvents = "SCREEN_EVENTS"
    case noScreenEvents = "NO_SCREEN_EVENTS"
    case morningActivity = "MORNING_ACTIVITY"
    case weakMorningActivity = "WEAK_MORNING_ACTIVITY"
    case eveningActivity = "EVENING_ACTIVITY"
    case matchesUsualSchedule = "MATCHES_USUAL_SCHEDULE"
    case typicalNightHours = "TYPICAL_NIGHT_HOURS"
    case unusualTime = "UNUSUAL_TIME"
    case charging = "CHARGING"
    case interruptions = "INTERRUPTIONS"
    case clockChanged = "CLOCK_CHANGED"
    case deviceOff = "DEVICE_OFF"
    case competingPeriod = "COMPETING_PERIOD"
    case sourceLimit = "SOURCE_LIMIT"
}

public struct Factor: Hashable, Codable, Sendable {
    public let code: FactorCode
    public let points: Int
}

public struct SleepEstimate: Hashable, Codable, Sendable {
    public let bedtime: Millis
    public let wakeTime: Millis
    /// Time between bedtime and wake time, minus the interruptions.
    public let sleepDuration: Millis
    public let interruptions: [TimeRange]
    public let longestInactivity: TimeRange
    public let score: Int
    public let confidence: Confidence
    public let factors: [Factor]
}

public enum SleepResult: Hashable, Codable, Sendable {
    case estimated(SleepEstimate)
    case insufficient(InsufficientReason)
}
