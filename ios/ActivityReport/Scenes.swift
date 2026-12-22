import DeviceActivity
import SwiftUI
import WellbeingCore

struct TodayScene: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .today
    let content: (ReportedDay) -> TodayReport

    func makeConfiguration(representing data: ReportResults) async -> ReportedDay { await ReportReader.day(data) }
}

struct AppsScene: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .apps
    let content: (ReportedDay) -> AppsReport

    func makeConfiguration(representing data: ReportResults) async -> ReportedDay { await ReportReader.day(data) }
}

struct HoursScene: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .hours
    let content: ([HourlyUsage]) -> HoursReport

    func makeConfiguration(representing data: ReportResults) async -> [HourlyUsage] { await ReportReader.hours(data) }
}

struct WeekScene: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .week
    let content: (ReportedWeek) -> WeekReport

    func makeConfiguration(representing data: ReportResults) async -> ReportedWeek { await ReportReader.week(data) }
}

struct LastNightScene: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .lastNight
    let content: (SleepResult) -> LastNightReport

    func makeConfiguration(representing data: ReportResults) async -> SleepResult {
        let hours = await ReportReader.hours(data)
        guard let first = hours.first(where: { $0.total > 0 }) else { return .insufficient(.noCoverage) }
        let calendar = Calendar.autoupdatingCurrent
        let now = Date()
        return SleepEstimator.estimate(
            SleepInput(
                night: Day(containing: now, calendar: calendar), calendar: calendar, now: now.millis, source: .hourlyUse,
                // Empty hours before the first use may mean that Screen Time was not on yet.
                coverage: [TimeRange(first.hour.start, max(first.hour.start, now.millis))],
                usage: HourlyUsage.usage(hours)))
    }
}
