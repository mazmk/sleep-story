package com.mazmk.sleepstory.engine

enum class TimelineState { APP_USE, SCREEN_ON, SCREEN_OFF, INACTIVE, SLEEP, UNKNOWN }

data class TimelineSegment(val interval: Interval, val state: TimelineState)

/** Divides a day into non-overlapping, gap-free states. */
object Timeline {
    /** Below this the phone was merely put down; above it, the user was doing something else. */
    private const val INACTIVE_AFTER = 30 * MINUTE_MS

    fun segments(
        activity: DeviceActivity,
        day: Interval,
        coverage: List<Interval>,
        sleep: List<Interval>,
        now: Long,
    ): List<TimelineSegment> {
        val known = coverage.mapNotNull { it.clippedTo(day) }
        val bounds = Interval(day.start, maxOf(day.start, minOf(day.end, now)))
        val apps = activity.sessions.map { it.interval }.merged()
        val screens = activity.screenPeriods.map { it.interval }.merged()
        // Measured on whole idle periods, so midnight does not turn a long one into two short ones.
        val idle = idlePeriods((apps + screens).merged())

        val cuts = sortedSetOf(bounds.start, bounds.end)
        for (i in known + apps + screens + sleep) {
            i.clippedTo(bounds)?.let {
                cuts += it.start
                cuts += it.end
            }
        }
        val out = ArrayList<TimelineSegment>()
        for ((start, end) in cuts.zipWithNext()) {
            val state = when {
                known.none { it.contains(start) } -> TimelineState.UNKNOWN
                apps.any { it.contains(start) } -> TimelineState.APP_USE
                screens.any { it.contains(start) } -> TimelineState.SCREEN_ON
                sleep.any { it.contains(start) } -> TimelineState.SLEEP
                idle.any { it.contains(start) && it.duration < INACTIVE_AFTER } -> TimelineState.SCREEN_OFF
                else -> TimelineState.INACTIVE
            }
            val last = out.lastOrNull()
            if (last?.state == state) {
                out[out.lastIndex] = TimelineSegment(Interval(last.interval.start, end), state)
            } else {
                out += TimelineSegment(Interval(start, end), state)
            }
        }
        return out
    }

    private fun idlePeriods(used: List<Interval>): List<Interval> =
        used.zipWithNext { a, b -> Interval(a.end, b.start) }
}
