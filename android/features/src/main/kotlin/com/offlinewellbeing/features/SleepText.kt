package com.offlinewellbeing.features

import androidx.annotation.StringRes
import com.offlinewellbeing.data.Night
import com.offlinewellbeing.engine.Confidence
import com.offlinewellbeing.engine.FactorCode
import com.offlinewellbeing.engine.InsufficientReason

/** The engine produces codes; this is the only place they become sentences. */
internal val InsufficientReason.text: Int
    @StringRes get() = when (this) {
        InsufficientReason.NO_COVERAGE -> R.string.reason_no_coverage
        InsufficientReason.PARTIAL_COVERAGE -> R.string.reason_partial_coverage
        InsufficientReason.NO_ACTIVITY -> R.string.reason_no_activity
        InsufficientReason.NO_LONG_INACTIVITY -> R.string.reason_no_long_inactivity
        InsufficientReason.TOO_LONG_INACTIVE -> R.string.reason_too_long_inactive
        InsufficientReason.NIGHT_IN_PROGRESS -> R.string.reason_night_in_progress
        InsufficientReason.WEAK_EVIDENCE -> R.string.reason_weak_evidence
    }

internal val FactorCode.text: Int
    @StringRes get() = when (this) {
        FactorCode.INACTIVITY_LENGTH -> R.string.factor_inactivity_length
        FactorCode.CONTINUOUS_DATA -> R.string.factor_continuous_data
        FactorCode.LIMITED_DATA_MARGIN -> R.string.factor_limited_data
        FactorCode.SCREEN_EVENTS -> R.string.factor_screen_events
        FactorCode.NO_SCREEN_EVENTS -> R.string.factor_no_screen_events
        FactorCode.MORNING_ACTIVITY -> R.string.factor_morning
        FactorCode.WEAK_MORNING_ACTIVITY -> R.string.factor_weak_morning
        FactorCode.EVENING_ACTIVITY -> R.string.factor_evening
        FactorCode.MATCHES_USUAL_SCHEDULE -> R.string.factor_usual_schedule
        FactorCode.TYPICAL_NIGHT_HOURS -> R.string.factor_typical_hours
        FactorCode.UNUSUAL_TIME -> R.string.factor_unusual_time
        FactorCode.CHARGING -> R.string.factor_charging
        FactorCode.INTERRUPTIONS -> R.string.factor_interruptions
        FactorCode.CLOCK_CHANGED -> R.string.factor_clock_changed
        FactorCode.DEVICE_OFF -> R.string.factor_device_off
        FactorCode.COMPETING_PERIOD -> R.string.factor_competing
        FactorCode.SOURCE_LIMIT -> R.string.factor_source_limit
    }

internal val Night.confidenceText: Int
    @StringRes get() = when {
        correction != null -> R.string.confirmed_by_you
        estimate?.confidence == Confidence.HIGH -> R.string.confidence_high
        estimate?.confidence == Confidence.MEDIUM -> R.string.confidence_medium
        estimate?.confidence == Confidence.LOW -> R.string.confidence_low
        else -> R.string.confidence_none
    }
