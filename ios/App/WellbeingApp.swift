import SwiftUI

@main
struct WellbeingApp: App {
    @StateObject private var model = AppModel()
    @StateObject private var screenTime = ScreenTimeAccess()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .environmentObject(screenTime)
                .onChange(of: scenePhase) { phase in
                    guard phase == .active else { return }
                    screenTime.refresh()
                    Task { await model.refresh() }
                }
        }
    }
}
