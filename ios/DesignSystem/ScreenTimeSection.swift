import DeviceActivity
import SwiftUI

/// A Screen Time report, or an honest reason why it cannot be shown.
struct ScreenTimeSection: View {
    enum Kind { case today, apps, hours, week, lastNight }

    let kind: Kind
    var date = Date()
    var height: CGFloat = 260
    @EnvironmentObject private var access: ScreenTimeAccess

    var body: some View {
        switch access.status {
        case .approved:
            if #available(iOS 16, *) {
                DeviceActivityReport(context, filter: filter).frame(minHeight: height)
            }
        case .unsupported:
            Notice(
                symbol: "iphone.slash", title: "Needs iOS 16",
                message: "Apple provides app usage reports from iOS 16. Sleep estimates work on this iPhone without them.")
        case .notDetermined:
            Notice(
                symbol: "hourglass", title: "See your app usage",
                message:
                    "With your permission, iOS can show Screen Time here. Apple draws these reports in a sealed space: this app can display them but cannot read, save or send what is in them.",
                actionTitle: "Allow Screen Time", action: { Task { await access.request() } })
            if access.requestFailed {
                Text("Screen Time access was not granted. You can try again at any time.")
                    .font(.footnote).foregroundColor(.secondary)
            }
        case .denied:
            Notice(
                symbol: "hourglass", title: "Screen Time is off",
                message: "Sleep estimates still work. To see app usage, allow access again.",
                actionTitle: "Allow Screen Time", action: { Task { await access.request() } })
        }
    }

    @available(iOS 16, *)
    private var context: DeviceActivityReport.Context {
        switch kind {
        case .today: return .today
        case .apps: return .apps
        case .hours: return .hours
        case .week: return .week
        case .lastNight: return .lastNight
        }
    }

    @available(iOS 16, *)
    private var filter: DeviceActivityFilter {
        let calendar = Calendar.autoupdatingCurrent
        let day = calendar.dateInterval(of: .day, for: date) ?? DateInterval(start: date, duration: 86_400)
        func back(_ days: Int) -> Date { calendar.date(byAdding: .day, value: -days, to: day.start) ?? day.start }
        let devices = DeviceActivityFilter.Devices([.iPhone, .iPad])
        switch kind {
        case .today, .apps:
            return DeviceActivityFilter(segment: .daily(during: day), devices: devices)
        case .hours:
            return DeviceActivityFilter(segment: .hourly(during: day), devices: devices)
        case .week:
            return DeviceActivityFilter(segment: .daily(during: DateInterval(start: back(6), end: day.end)), devices: devices)
        case .lastNight:
            return DeviceActivityFilter(segment: .hourly(during: DateInterval(start: back(2), end: day.end)), devices: devices)
        }
    }
}
