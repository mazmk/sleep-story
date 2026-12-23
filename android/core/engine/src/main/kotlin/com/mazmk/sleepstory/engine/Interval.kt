package com.mazmk.sleepstory.engine

/** Half-open time range `[start, end)` in epoch milliseconds. */
data class Interval(val start: Long, val end: Long) {
    init {
        require(end >= start) { "Interval ends before it starts" }
    }

    val duration: Long get() = end - start

    fun overlaps(other: Interval): Boolean = start < other.end && other.start < end

    fun contains(instant: Long): Boolean = instant in start until end

    /** The part of this interval inside [bounds], or null when nothing of non-zero length remains. */
    fun clippedTo(bounds: Interval): Interval? {
        val s = maxOf(start, bounds.start)
        val e = minOf(end, bounds.end)
        return if (e > s) Interval(s, e) else null
    }
}

/** Sorts and joins overlapping or touching intervals. */
fun Iterable<Interval>.merged(): List<Interval> {
    val out = ArrayList<Interval>()
    for (next in sortedBy { it.start }) {
        val last = out.lastOrNull()
        if (last != null && next.start <= last.end) {
            out[out.lastIndex] = Interval(last.start, maxOf(last.end, next.end))
        } else {
            out += next
        }
    }
    return out
}

const val MINUTE_MS: Long = 60_000L
const val HOUR_MS: Long = 60 * MINUTE_MS
