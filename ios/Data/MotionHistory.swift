import CoreMotion
import Foundation
import WellbeingCore

enum MotionAccess {
    /// This device has no motion coprocessor, or it is a simulator.
    case unavailable
    case notDetermined
    case denied
    case authorized
}

/// Reads the movement history that iOS already keeps. No background work is involved.
final class MotionHistory {
    private let manager = CMMotionActivityManager()

    var access: MotionAccess {
        guard CMMotionActivityManager.isActivityAvailable() else { return .unavailable }
        switch CMMotionActivityManager.authorizationStatus() {
        case .notDetermined: return .notDetermined
        case .authorized: return .authorized
        default: return .denied
        }
    }

    func samples(from start: Date, to end: Date) async throws -> [MotionSample] {
        try await withCheckedThrowingContinuation { continuation in
            manager.queryActivityStarting(from: start, to: end, to: OperationQueue()) { activities, error in
                if let activities {
                    continuation.resume(returning: activities.map(MotionSample.init))
                } else if let error = error as NSError?, error.domain == CMErrorDomain,
                    error.code == Int(CMErrorMotionActivityNotAuthorized.rawValue)
                {
                    // Declining is a choice, not a failure; `access` reports it.
                    continuation.resume(returning: [])
                } else if let error {
                    continuation.resume(throwing: error)
                } else {
                    continuation.resume(returning: [])
                }
            }
        }
    }
}

extension MotionSample {
    fileprivate init(_ activity: CMMotionActivity) {
        let state: State
        if activity.automotive {
            // Checked first: stopped at a light is both automotive and stationary.
            state = .automotive
        } else if activity.walking {
            state = .walking
        } else if activity.running {
            state = .running
        } else if activity.cycling {
            state = .cycling
        } else if activity.stationary {
            state = .stationary
        } else {
            state = .unclassified
        }
        self.init(timestamp: activity.startDate.millis, state: state)
    }
}
