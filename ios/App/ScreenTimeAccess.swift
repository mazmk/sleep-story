import FamilyControls
import Foundation

/// Permission to show Apple's Screen Time reports, which need iOS 16.
@MainActor
final class ScreenTimeAccess: ObservableObject {
    enum Status {
        case unsupported
        case notDetermined
        case denied
        case approved
    }

    @Published private(set) var status: Status = .notDetermined
    @Published private(set) var requestFailed = false

    init() { refresh() }

    func refresh() {
        guard #available(iOS 16, *) else {
            status = .unsupported
            return
        }
        switch AuthorizationCenter.shared.authorizationStatus {
        case .notDetermined: status = .notDetermined
        case .denied: status = .denied
        // Later systems add more kinds of approval.
        default: status = .approved
        }
    }

    func request() async {
        guard #available(iOS 16, *) else { return }
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
            requestFailed = false
        } catch {
            requestFailed = true
        }
        refresh()
    }
}
