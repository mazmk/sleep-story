import DeviceActivity
import SwiftUI

@available(iOS 16, *)
extension DeviceActivityReport.Context {
    static let today = Self("today")
    static let apps = Self("apps")
    static let hours = Self("hours")
    static let week = Self("week")
    static let lastNight = Self("lastNight")
}
