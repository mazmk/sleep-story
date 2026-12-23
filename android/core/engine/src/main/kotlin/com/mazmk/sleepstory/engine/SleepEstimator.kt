package com.mazmk.sleepstory.engine

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic, explainable estimate of one night's sleep from phone inactivity.
 *
 * The method is specified in docs/sleep-estimation.md and mirrored by the Swift engine. Both run
 * shared/sleep-fixtures, so any change here must be made there too.
 */
object SleepEstimator {
    private const val MIN_SLEEP = 3 * HOUR_MS
    private const val MAX_SLEEP = 16 * HOUR_MS
    private const val MIN_ANCHOR = 90 * MINUTE_MS
    private const val MAX_BRIDGED_SPAN = 12 * HOUR_MS
    private const val MAX_STRONG_INTERRUPTION = 10 * MINUTE_MS
    private const val MAX_WEAK_INTERRUPTION = 2 * MINUTE_MS
    private const val SHORT_SLEEP = 5 * HOUR_MS
    private const val UNUSUAL_TIMING = 0.2
    private const val MIN_HISTORY = 3
    private const val DEFAULT_MIDPOINT = 3 * 60
    private const val TYPICAL_BEDTIME = 23 * 60

    /**
     * The 24 hours, 18:00 to 18:00, whose sleep belongs to [night]. A sleep period belongs to the
     * night that contains its midpoint, so daytime sleepers are covered and nothing counts twice.
     */
    fun window(night: LocalDate, zone: ZoneId): Interval = Interval(
        night.minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli(),
        night.atTime(18, 0).atZone(zone).toInstant().toEpochMilli(),
    )

    /** The range of raw activity [estimate] needs in order to see periods that cross the window. */
    fun requiredRange(night: LocalDate, zone: ZoneId): Interval =
        window(night, zone).let { Interval(it.start - 12 * HOUR_MS, it.end + 12 * HOUR_MS) }

    private class Gap(val interval: Interval, val startKnown: Boolean, val endKnown: Boolean)

    private class Candidate(
        val gaps: List<Gap>,
        val interruptions: List<UsagePeriod>,
        val span: Interval,
        val timing: Double,
    ) {
        val asleep: Long = gaps.sumOf { it.interval.duration }
        val plausibility: Double = durationPlausibility(asleep)
        val rank: Double = plausibility * (0.4 + 0.6 * timing)
        val startKnown get() = gaps.first().startKnown
        val endKnown get() = gaps.last().endKnown
    }

    private class Schedule(val bed: Int, val wake: Int) {
        val midpoint = ClockTime.midpoint(bed, wake)
    }

    fun estimate(input: SleepInput): SleepResult {
        val window = window(input.night, input.zone)
        val required = requiredRange(input.night, input.zone)
        if (input.now <= window.start) return insufficient(InsufficientReason.NO_COVERAGE)
        val search = Interval(required.start, min(required.end, input.now))

        val coverage = input.coverage.mapNotNull { it.clippedTo(search) }.merged()
        if (coverage.none { it.overlaps(window) }) return insufficient(InsufficientReason.NO_COVERAGE)
        val usage = normalise(input.usage, search)
        if (usage.isEmpty()) return insufficient(InsufficientReason.NO_ACTIVITY)

        val schedule = usualSchedule(input.history)
        val candidates = coverage
            .flatMap { candidatesIn(it, usage, schedule, input.zone) }
            .filter { window.contains(it.span.start + it.span.duration / 2) }
            .sortedWith(compareByDescending<Candidate> { it.rank }.thenBy { it.span.start })

        val best = candidates.firstOrNull() ?: return insufficient(InsufficientReason.NO_LONG_INACTIVITY)
        // A quiet afternoon must not hide the fact that the phone was also unused all night.
        val unusedTooLong = candidates.any { it.asleep >= MAX_SLEEP }
        return when {
            unusedTooLong && (best.asleep >= MAX_SLEEP || !best.endKnown) ->
                insufficient(InsufficientReason.TOO_LONG_INACTIVE)
            !best.endKnown && best.span.end == input.now -> insufficient(InsufficientReason.NIGHT_IN_PROGRESS)
            !best.startKnown || !best.endKnown -> insufficient(InsufficientReason.PARTIAL_COVERAGE)
            // A quiet spell at an odd hour only counts if we know the usual hours held no sleep.
            best.timing < UNUSUAL_TIMING && coverage.none { it.start <= window.start && it.end >= best.span.end } ->
                insufficient(InsufficientReason.PARTIAL_COVERAGE)

            else -> score(input, best, candidates.getOrNull(1), usage, coverage, schedule)
        }
    }

    // Finding candidates

    /** Clips to the search range and merges overlaps. A merged period is strong if any part was. */
    private fun normalise(usage: List<UsagePeriod>, search: Interval): List<UsagePeriod> {
        val out = ArrayList<UsagePeriod>()
        val clipped = usage.mapNotNull { u -> u.interval.clippedTo(search)?.let { UsagePeriod(it, u.strong) } }
        for (next in clipped.sortedBy { it.interval.start }) {
            val last = out.lastOrNull()
            if (last != null && next.interval.start <= last.interval.end) {
                val joined = Interval(last.interval.start, max(last.interval.end, next.interval.end))
                out[out.lastIndex] = UsagePeriod(joined, last.strong || next.strong)
            } else {
                out += next
            }
        }
        return out
    }

    private fun candidatesIn(
        coverage: Interval,
        allUsage: List<UsagePeriod>,
        schedule: Schedule?,
        zone: ZoneId,
    ): List<Candidate> {
        val usage = allUsage.mapNotNull { u -> u.interval.clippedTo(coverage)?.let { UsagePeriod(it, u.strong) } }
        // gaps[i] is followed by usage[i], so usage[i] always separates gaps[i] and gaps[i + 1].
        val gaps = ArrayList<Gap>()
        var cursor = coverage.start
        var startKnown = false
        for (u in usage) {
            gaps += Gap(Interval(cursor, u.interval.start), startKnown, true)
            cursor = u.interval.end
            startKnown = true
        }
        gaps += Gap(Interval(cursor, coverage.end), startKnown, false)

        val used = BooleanArray(gaps.size)
        val order = gaps.indices.sortedWith(compareByDescending<Int> { gaps[it].interval.duration }.thenBy { it })
        val out = ArrayList<Candidate>()
        for (anchor in order) {
            if (used[anchor] || gaps[anchor].interval.duration < MIN_ANCHOR) continue
            var first = anchor
            var last = anchor
            while (first > 0 && !used[first - 1] &&
                canBridge(gaps[first - 1], usage[first - 1], gaps[last].interval.end, true, schedule, zone)
            ) {
                first--
            }
            while (last < gaps.lastIndex && !used[last + 1] &&
                canBridge(gaps[last + 1], usage[last], gaps[first].interval.start, false, schedule, zone)
            ) {
                last++
            }
            for (i in first..last) used[i] = true
            val span = Interval(gaps[first].interval.start, gaps[last].interval.end)
            val candidate = Candidate(
                gaps = gaps.subList(first, last + 1).toList(),
                interruptions = usage.subList(first, last).toList(),
                span = span,
                timing = timing(span, schedule, zone),
            )
            if (candidate.asleep >= MIN_SLEEP) out += candidate
        }
        return out
    }

    /**
     * Whether a brief use of the phone was probably an interruption in one sleep, rather than the
     * end or the beginning of it. [farEdge] is the opposite end of the block being extended.
     */
    private fun canBridge(
        gap: Gap,
        between: UsagePeriod,
        farEdge: Long,
        backwards: Boolean,
        schedule: Schedule?,
        zone: ZoneId,
    ): Boolean {
        val used = between.interval.duration
        val newEdge = if (backwards) gap.interval.start else gap.interval.end
        val span = if (backwards) farEdge - newEdge else newEdge - farEdge
        if (span > MAX_BRIDGED_SPAN) return false
        if (!between.strong && used <= MAX_WEAK_INTERRUPTION) return gap.interval.duration >= 30 * MINUTE_MS
        if (used > MAX_STRONG_INTERRUPTION) return false
        // Real use followed by silence that has not ended yet, or preceded by silence with no known
        // beginning, says nothing about whether the user was asleep on the other side.
        if (!gap.startKnown || !gap.endKnown) return false
        // An evening away from the phone followed by one last check looks like an interruption, so
        // extending backwards needs stronger evidence than extending forwards.
        if (gap.interval.duration < (if (backwards) 120 else 90) * MINUTE_MS) return false
        // Without a known schedule, a quiet evening must still not be joined to the night.
        val usual = if (backwards) schedule?.bed ?: TYPICAL_BEDTIME else schedule?.wake ?: return true
        val oldEdge = if (backwards) between.interval.end else between.interval.start
        return ClockTime.distance(ClockTime.minuteOfDay(newEdge, zone), usual) <=
            ClockTime.distance(ClockTime.minuteOfDay(oldEdge, zone), usual)
    }

    private fun usualSchedule(history: List<HistoryNight>): Schedule? {
        if (history.size < MIN_HISTORY) return null
        val bed = ClockTime.medoid(history.map { it.bedMinute to it.weight }) ?: return null
        val wake = ClockTime.medoid(history.map { it.wakeMinute to it.weight }) ?: return null
        return Schedule(bed, wake)
    }

    /** 1 when the middle of the period is at the expected time, falling to 0 six hours away. */
    private fun timing(span: Interval, schedule: Schedule?, zone: ZoneId): Double {
        val middle = ClockTime.minuteOfDay(span.start + span.duration / 2, zone)
        val distance = ClockTime.distance(middle, schedule?.midpoint ?: DEFAULT_MIDPOINT)
        return max(0.0, 1 - distance / 360.0)
    }

    private val PLAUSIBILITY = listOf(3.0 to 0.35, 5.0 to 0.75, 6.5 to 1.0, 10.0 to 1.0, 12.0 to 0.6, 16.0 to 0.0)

    private fun durationPlausibility(duration: Long): Double {
        val hours = duration.toDouble() / HOUR_MS
        if (hours < PLAUSIBILITY.first().first || hours >= PLAUSIBILITY.last().first) return 0.0
        val i = PLAUSIBILITY.indexOfLast { it.first <= hours }
        val (x0, y0) = PLAUSIBILITY[i]
        val (x1, y1) = PLAUSIBILITY[i + 1]
        return y0 + (y1 - y0) * (hours - x0) / (x1 - x0)
    }

    // Confidence

    private fun score(
        input: SleepInput,
        best: Candidate,
        runnerUp: Candidate?,
        usage: List<UsagePeriod>,
        coverage: List<Interval>,
        schedule: Schedule?,
    ): SleepResult {
        val span = best.span
        val factors = ArrayList<Factor>()
        fun add(code: FactorCode, points: Int) {
            factors += Factor(code, points)
        }

        add(FactorCode.INACTIVITY_LENGTH, roundHalfUp(25 * best.plausibility))

        val margin = coverage.any { it.start <= span.start - HOUR_MS && it.end >= span.end + HOUR_MS }
        if (margin) add(FactorCode.CONTINUOUS_DATA, 20) else add(FactorCode.LIMITED_DATA_MARGIN, 10)

        if (input.hasScreenEvents) add(FactorCode.SCREEN_EVENTS, 10) else add(FactorCode.NO_SCREEN_EVENTS, 0)

        val morning = Interval(span.end, span.end + 30 * MINUTE_MS)
        if (usage.any { it.strong && it.interval.overlaps(morning) }) {
            add(FactorCode.MORNING_ACTIVITY, 15)
        } else {
            add(FactorCode.WEAK_MORNING_ACTIVITY, 7)
        }

        val evening = Interval(span.start - HOUR_MS, span.start)
        if (usage.any { it.strong && it.interval.overlaps(evening) }) add(FactorCode.EVENING_ACTIVITY, 10)

        if (best.timing < UNUSUAL_TIMING) {
            // Someone may well sleep by day, but not if their schedule says otherwise, and a few
            // quiet hours by day are more likely to be work.
            add(FactorCode.UNUSUAL_TIME, if (schedule != null || best.asleep < SHORT_SLEEP) -25 else -10)
        } else if (schedule != null) {
            add(FactorCode.MATCHES_USUAL_SCHEDULE, roundHalfUp(15 * best.timing))
        } else {
            add(FactorCode.TYPICAL_NIGHT_HOURS, roundHalfUp(8 * best.timing))
        }

        if (input.chargingSamples.any(span::contains)) add(FactorCode.CHARGING, 5)

        if (best.interruptions.isNotEmpty()) {
            val penalty = best.interruptions.sumOf { u -> if (u.strong) 6L else 2L }.toInt()
            add(FactorCode.INTERRUPTIONS, -min(24, penalty))
        }
        if (input.clockChanges.any(span::contains)) add(FactorCode.CLOCK_CHANGED, -15)
        if (input.deviceOff.any { it.overlaps(span) }) add(FactorCode.DEVICE_OFF, -10)
        if (runnerUp != null && runnerUp.rank >= 0.8 * best.rank) add(FactorCode.COMPETING_PERIOD, -12)

        val raw = factors.sumOf { it.points }.coerceIn(0, 100)
        val total = min(raw, input.source.maxScore)
        if (total < raw) add(FactorCode.SOURCE_LIMIT, total - raw)

        val confidence = when {
            total >= 75 -> Confidence.HIGH
            total >= 50 -> Confidence.MEDIUM
            total >= 30 -> Confidence.LOW
            else -> return insufficient(InsufficientReason.WEAK_EVIDENCE)
        }
        return SleepResult.Estimated(
            bedtime = span.start,
            wakeTime = span.end,
            sleepDuration = best.asleep,
            interruptions = best.interruptions.map { it.interval },
            longestInactivity = best.gaps.maxBy { it.interval.duration }.interval,
            score = total,
            confidence = confidence,
            factors = factors,
        )
    }

    private fun insufficient(reason: InsufficientReason) = SleepResult.Insufficient(reason)
}
