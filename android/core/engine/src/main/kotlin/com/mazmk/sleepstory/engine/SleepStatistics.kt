package com.mazmk.sleepstory.engine

import java.time.LocalDate

/** A night with known times: estimated, or confirmed by the user. */
data class SleepNight(
    val date: LocalDate,
    val bedMinute: Int,
    val wakeMinute: Int,
    val sleepDuration: Long,
)

enum class Regularity { REGULAR, VARIABLE, IRREGULAR }

data class SleepStatistics(
    val nights: Int,
    val averageBedMinute: Int?,
    val averageWakeMinute: Int?,
    val averageDuration: Long,
    /** Average distance from the average bedtime, in minutes. */
    val bedVariation: Int?,
    val wakeVariation: Int?,
    /** 0..100, or null with fewer than three nights. */
    val consistency: Int?,
) {
    val regularity: Regularity?
        get() = consistency?.let {
            when {
                it >= 70 -> Regularity.REGULAR
                it >= 40 -> Regularity.VARIABLE
                else -> Regularity.IRREGULAR
            }
        }

    companion object {
        const val MIN_NIGHTS = 3

        fun of(nights: List<SleepNight>): SleepStatistics? {
            if (nights.isEmpty()) return null
            val bed = ClockTime.mean(nights.map { it.bedMinute })
            val wake = ClockTime.mean(nights.map { it.wakeMinute })
            val bedVariation = bed?.let { variation(nights.map(SleepNight::bedMinute), it) }
            val wakeVariation = wake?.let { variation(nights.map(SleepNight::wakeMinute), it) }
            val consistency = when {
                nights.size < MIN_NIGHTS -> null
                bedVariation == null || wakeVariation == null -> 0
                // 15 minutes of variation is as regular as people get; two hours is no schedule.
                else -> roundHalfUp(100 * (1 - ((bedVariation + wakeVariation) / 2.0 - 15) / 105)).coerceIn(0, 100)
            }
            return SleepStatistics(
                nights = nights.size,
                averageBedMinute = bed,
                averageWakeMinute = wake,
                averageDuration = nights.sumOf { it.sleepDuration } / nights.size,
                bedVariation = bedVariation,
                wakeVariation = wakeVariation,
                consistency = consistency,
            )
        }

        /** Minutes by which the average bedtime moved between two periods. Positive means later. */
        fun bedtimeShift(earlier: List<SleepNight>, recent: List<SleepNight>): Int? {
            if (earlier.size < MIN_NIGHTS || recent.size < MIN_NIGHTS) return null
            val from = ClockTime.mean(earlier.map { it.bedMinute }) ?: return null
            val to = ClockTime.mean(recent.map { it.bedMinute }) ?: return null
            return ClockTime.signedDifference(from, to)
        }

        private fun variation(minutes: List<Int>, mean: Int): Int =
            roundHalfUp(minutes.sumOf { ClockTime.distance(it, mean) }.toDouble() / minutes.size)
    }
}
