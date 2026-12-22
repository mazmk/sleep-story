import Foundation
import WellbeingCore

/// Used by both the app and the report extension.
enum Format {
    static func duration(_ value: Millis) -> String { duration(value, style: .abbreviated) }

    /// Written out for VoiceOver.
    static func spokenDuration(_ value: Millis) -> String { duration(value, style: .full) }

    private static func duration(_ value: Millis, style: DateComponentsFormatter.UnitsStyle) -> String {
        let formatter = DateComponentsFormatter()
        formatter.allowedUnits = [.hour, .minute]
        formatter.unitsStyle = style
        formatter.zeroFormattingBehavior = .dropLeading
        if value > 0 && value < minuteMs { return "< " + (formatter.string(from: 60) ?? "1m") }
        return formatter.string(from: Double(value) / 1000) ?? ""
    }

    static func time(_ value: Millis) -> String {
        Date(millis: value).formatted(date: .omitted, time: .shortened)
    }

    static func time(minuteOfDay: Int) -> String {
        let calendar = Calendar.autoupdatingCurrent
        // A fixed date without a clock change, so 02:30 always exists.
        let date = calendar.date(from: DateComponents(year: 2026, month: 1, day: 15, hour: minuteOfDay / 60, minute: minuteOfDay % 60))
        return date?.formatted(date: .omitted, time: .shortened) ?? ""
    }

    static func day(_ day: Day) -> String {
        day.at(hour: 12, calendar: .autoupdatingCurrent).formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
    }
}
