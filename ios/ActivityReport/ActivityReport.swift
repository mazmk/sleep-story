import DeviceActivity
import SwiftUI

/// Runs in Apple's sandbox: it can draw Screen Time data but has no way to store or send it.
@main
struct ActivityReport: DeviceActivityReportExtension {
    var body: some DeviceActivityReportScene {
        TodayScene { TodayReport(day: $0) }
        AppsScene { AppsReport(day: $0) }
        HoursScene { HoursReport(hours: $0) }
        WeekScene { WeekReport(week: $0) }
        LastNightScene { LastNightReport(result: $0) }
    }
}
