package com.offlinewellbeing.engine

import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Arithmetic on minutes-of-day (0..1439), where 23:50 and 00:10 are 20 minutes apart.
 */
object ClockTime {
    const val MINUTES_PER_DAY = 1440

    fun minuteOfDay(epochMs: Long, zone: ZoneId): Int {
        val time = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalTime()
        return time.hour * 60 + time.minute
    }

    fun normalise(minute: Int): Int = Math.floorMod(minute, MINUTES_PER_DAY)

    /** Shortest signed distance from [from] to [to], in -720..719. Positive means later. */
    fun signedDifference(from: Int, to: Int): Int =
        Math.floorMod(to - from + 720, MINUTES_PER_DAY) - 720

    fun distance(a: Int, b: Int): Int = abs(signedDifference(a, b))

    /** The midpoint of a period that starts at [start] and runs forward to [end]. */
    fun midpoint(start: Int, end: Int): Int = normalise(start + Math.floorMod(end - start, MINUTES_PER_DAY) / 2)

    fun mean(minutes: List<Int>): Int? {
        if (minutes.isEmpty()) return null
        val toRadians = 2 * PI / MINUTES_PER_DAY
        val x = minutes.sumOf { cos(it * toRadians) }
        val y = minutes.sumOf { sin(it * toRadians) }
        // Times spread evenly around the clock have no meaningful average.
        if (abs(x) < 1e-6 && abs(y) < 1e-6) return null
        return normalise(roundHalfUp(atan2(y, x) / toRadians))
    }

    /**
     * The member with the smallest weighted distance to all others. Unlike a mean, one very unusual
     * night cannot drag it away from the usual schedule. Ties resolve to the earliest in the list.
     */
    fun medoid(weighted: List<Pair<Int, Int>>): Int? =
        weighted.minByOrNull { (candidate, _) ->
            weighted.sumOf { (minute, weight) -> distance(candidate, minute) * weight }
        }?.first
}

/** Rounds halves towards positive infinity, so the Kotlin and Swift engines agree exactly. */
internal fun roundHalfUp(value: Double): Int = floor(value + 0.5).toInt()
