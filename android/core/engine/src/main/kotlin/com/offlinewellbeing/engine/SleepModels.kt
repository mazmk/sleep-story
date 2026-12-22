package com.offlinewellbeing.engine

import java.time.LocalDate
import java.time.ZoneId

/** What the activity intervals were derived from. Weaker sources have a confidence ceiling. */
enum class SignalSource(val maxScore: Int) {
    /** Exact, OS-reported phone use (Android usage events). */
    PHONE_USE(100),

    /** Movement of the phone (iOS CoreMotion). A still phone is not necessarily an unused phone. */
    MOTION(70),

    /** Phone use known only per hour (iOS Screen Time reports). */
    HOURLY_USE(65),
}

/**
 * A period in which the phone was in use.
 *
 * @property strong true for deliberate use (unlock, app use, walking with the phone); false for
 * something that may not involve a person at all, such as a notification lighting the screen.
 */
data class UsagePeriod(val interval: Interval, val strong: Boolean)

/** A past night, used to learn the user's usual schedule. User-confirmed nights carry more weight. */
data class HistoryNight(val bedMinute: Int, val wakeMinute: Int, val weight: Int = 1)

data class SleepInput(
    /** The date the user woke up on. */
    val night: LocalDate,
    val zone: ZoneId,
    val now: Long,
    val source: SignalSource,
    /** False when the OS cannot report screen on/off, so only app use is known. */
    val hasScreenEvents: Boolean,
    /** When monitoring data exists at all. Outside this, silence means "unknown", not "inactive". */
    val coverage: List<Interval>,
    val usage: List<UsagePeriod>,
    val deviceOff: List<Interval> = emptyList(),
    val clockChanges: List<Long> = emptyList(),
    val chargingSamples: List<Long> = emptyList(),
    val history: List<HistoryNight> = emptyList(),
)

enum class Confidence { HIGH, MEDIUM, LOW }

enum class InsufficientReason {
    NO_COVERAGE,
    PARTIAL_COVERAGE,
    NO_ACTIVITY,
    NO_LONG_INACTIVITY,
    TOO_LONG_INACTIVE,
    NIGHT_IN_PROGRESS,
    WEAK_EVIDENCE,
}

/** One reason the score went up or down. The UI turns these into sentences. */
enum class FactorCode {
    INACTIVITY_LENGTH,
    CONTINUOUS_DATA,
    LIMITED_DATA_MARGIN,
    SCREEN_EVENTS,
    NO_SCREEN_EVENTS,
    MORNING_ACTIVITY,
    WEAK_MORNING_ACTIVITY,
    EVENING_ACTIVITY,
    MATCHES_USUAL_SCHEDULE,
    TYPICAL_NIGHT_HOURS,
    UNUSUAL_TIME,
    CHARGING,
    INTERRUPTIONS,
    CLOCK_CHANGED,
    DEVICE_OFF,
    COMPETING_PERIOD,
    SOURCE_LIMIT,
}

data class Factor(val code: FactorCode, val points: Int)

sealed interface SleepResult {
    data class Estimated(
        val bedtime: Long,
        val wakeTime: Long,
        /** Time between bedtime and wake time, minus the interruptions. */
        val sleepDuration: Long,
        val interruptions: List<Interval>,
        val longestInactivity: Interval,
        val score: Int,
        val confidence: Confidence,
        val factors: List<Factor>,
    ) : SleepResult

    data class Insufficient(val reason: InsufficientReason) : SleepResult
}
