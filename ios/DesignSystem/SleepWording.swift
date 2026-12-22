import SwiftUI
import WellbeingCore

/// The engine produces codes; this is the only place they become sentences.
extension InsufficientReason {
    var explanation: LocalizedStringKey {
        switch self {
        case .noCoverage: return "There are no movement records for this night."
        case .partialCoverage: return "Records cover only part of this night, so the bedtime or wake-up time is unknown."
        case .noActivity: return "Your iPhone did not move at all, so it cannot say when you slept."
        case .noLongInactivity: return "There was no quiet period long enough to be a night's sleep."
        case .tooLongInactive: return "Your iPhone was still for so long that it was probably left somewhere."
        case .nightInProgress: return "The night does not look finished yet. Check again once you are up."
        case .weakEvidence: return "The signals contradict each other too much to make a fair estimate."
        }
    }
}

extension FactorCode {
    var explanation: LocalizedStringKey {
        switch self {
        case .inactivityLength: return "Length of the quiet period"
        case .continuousData: return "Complete records before and after"
        case .limitedDataMargin: return "Records start or stop close to this night"
        case .screenEvents: return "Exact screen on and off times"
        case .noScreenEvents: return "iOS does not share screen on and off times"
        case .morningActivity: return "Clear movement after waking"
        case .weakMorningActivity: return "Little movement after waking"
        case .eveningActivity: return "Movement shortly before bed"
        case .matchesUsualSchedule: return "Close to your usual schedule"
        case .typicalNightHours: return "At typical night-time hours"
        case .unusualTime: return "An unusual time to sleep"
        case .charging: return "iPhone was charging"
        case .interruptions: return "Movement during the night"
        case .clockChanged: return "The clock was changed"
        case .deviceOff: return "iPhone was switched off"
        case .competingPeriod: return "Another quiet period was almost as likely"
        case .sourceLimit: return "Movement is indirect evidence, so confidence is limited"
        }
    }
}
