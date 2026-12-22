import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings
import SwiftUI  // Together with DeviceActivity, provides DeviceActivityResults
import WellbeingCore

struct ReportedApp: Identifiable {
    let id: String
    let name: String
    let token: ApplicationToken?
    var total: Millis
    var pickups: Int
    var notifications: Int
}

struct ReportedDay {
    var total: Millis = 0
    var apps: [ReportedApp] = []
    var pickups = 0
    var firstPickup: Millis?
    var longestSession: TimeRange?
}

struct ReportedWeek {
    struct Bar: Identifiable {
        let date: Date
        let total: Millis
        var id: Date { date }
    }

    var bars: [Bar] = []
    var apps: [ReportedApp] = []

    /// Counts only days with use, so days before Screen Time was on do not drag it down.
    var average: Millis? {
        let used = bars.filter { $0.total > 0 }
        return used.isEmpty ? nil : used.reduce(0) { $0 + $1.total } / Millis(used.count)
    }
}

typealias ReportResults = DeviceActivityResults<DeviceActivityData>

enum ReportReader {
    static func day(_ results: ReportResults) async -> ReportedDay {
        var day = ReportedDay()
        var apps: [String: ReportedApp] = [:]
        for await data in results {
            for await segment in data.activitySegments {
                day.total += millis(segment.totalActivityDuration)
                day.pickups += segment.totalPickupsWithoutApplicationActivity
                if let pickup = segment.firstPickup?.millis { day.firstPickup = min(day.firstPickup ?? pickup, pickup) }
                if let longest = segment.longestActivity.map(range), longest.duration > day.longestSession?.duration ?? 0 {
                    day.longestSession = longest
                }
                await collect(segment, into: &apps)
            }
        }
        day.apps = sorted(apps)
        day.pickups += day.apps.reduce(0) { $0 + $1.pickups }
        return day
    }

    static func week(_ results: ReportResults) async -> ReportedWeek {
        var totals: [Date: Millis] = [:]
        var apps: [String: ReportedApp] = [:]
        for await data in results {
            for await segment in data.activitySegments {
                totals[segment.dateInterval.start, default: 0] += millis(segment.totalActivityDuration)
                await collect(segment, into: &apps)
            }
        }
        return ReportedWeek(
            bars: totals.map { .init(date: $0.key, total: $0.value) }.sorted { $0.date < $1.date }, apps: sorted(apps))
    }

    static func hours(_ results: ReportResults) async -> [HourlyUsage] {
        var hours: [HourlyUsage] = []
        for await data in results {
            for await segment in data.activitySegments {
                hours.append(
                    HourlyUsage(
                        hour: range(segment.dateInterval), total: millis(segment.totalActivityDuration),
                        firstPickup: segment.firstPickup?.millis, longestSession: segment.longestActivity.map(range)))
            }
        }
        return hours.sorted { $0.hour.start < $1.hour.start }
    }

    private static func collect(
        _ segment: DeviceActivityData.ActivitySegment, into apps: inout [String: ReportedApp]
    ) async {
        for await category in segment.categories {
            for await activity in category.applications {
                let app = activity.application
                let name = app.localizedDisplayName ?? app.bundleIdentifier ?? "App"
                let id = app.bundleIdentifier ?? name
                var entry = apps[id] ?? ReportedApp(id: id, name: name, token: app.token, total: 0, pickups: 0, notifications: 0)
                entry.total += millis(activity.totalActivityDuration)
                entry.pickups += activity.numberOfPickups
                entry.notifications += activity.numberOfNotifications
                apps[id] = entry
            }
        }
    }

    private static func sorted(_ apps: [String: ReportedApp]) -> [ReportedApp] {
        apps.values.filter { $0.total > 0 }.sorted { $0.total != $1.total ? $0.total > $1.total : $0.id < $1.id }
    }

    private static func millis(_ interval: TimeInterval) -> Millis { Millis((interval * 1000).rounded()) }

    private static func range(_ interval: DateInterval) -> TimeRange { TimeRange(interval.start.millis, interval.end.millis) }
}
