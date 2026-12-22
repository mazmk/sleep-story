import Foundation

/// Deterministic, explainable estimate of one night's sleep from phone inactivity.
///
/// The method is specified in docs/sleep-estimation.md and mirrored by the Kotlin engine. Both run
/// shared/sleep-fixtures, so any change here must be made there too.
public enum SleepEstimator {
    private static let minSleep = 3 * hourMs
    private static let maxSleep = 16 * hourMs
    private static let minAnchor = 90 * minuteMs
    private static let maxBridgedSpan = 12 * hourMs
    private static let maxStrongInterruption = 10 * minuteMs
    private static let maxWeakInterruption = 2 * minuteMs
    private static let shortSleep = 5 * hourMs
    private static let unusualTiming = 0.2
    private static let minHistory = 3
    private static let defaultMidpoint = 3 * 60
    private static let typicalBedtime = 23 * 60

    /// The 24 hours, 18:00 to 18:00, whose sleep belongs to `night`. A sleep period belongs to the
    /// night that contains its midpoint, so daytime sleepers are covered and nothing counts twice.
    public static func window(_ night: Day, _ calendar: Calendar) -> TimeRange {
        TimeRange(
            night.adding(-1, calendar: calendar).at(hour: 18, calendar: calendar).millis,
            night.at(hour: 18, calendar: calendar).millis
        )
    }

    /// The range of raw activity `estimate` needs in order to see periods that cross the window.
    public static func requiredRange(_ night: Day, _ calendar: Calendar) -> TimeRange {
        let w = window(night, calendar)
        return TimeRange(w.start - 12 * hourMs, w.end + 12 * hourMs)
    }

    private struct Gap {
        let range: TimeRange
        let startKnown: Bool
        let endKnown: Bool
    }

    private struct Candidate {
        let gaps: [Gap]
        let interruptions: [UsagePeriod]
        let span: TimeRange
        let timing: Double
        let asleep: Millis
        let plausibility: Double
        let rank: Double

        init(gaps: [Gap], interruptions: [UsagePeriod], span: TimeRange, timing: Double) {
            self.gaps = gaps
            self.interruptions = interruptions
            self.span = span
            self.timing = timing
            asleep = gaps.reduce(0) { $0 + $1.range.duration }
            plausibility = durationPlausibility(asleep)
            rank = plausibility * (0.4 + 0.6 * timing)
        }

        var startKnown: Bool { gaps.first!.startKnown }
        var endKnown: Bool { gaps.last!.endKnown }
    }

    private struct Schedule {
        let bed: Int
        let wake: Int
        var midpoint: Int { ClockTime.midpoint(bed, wake) }
    }

    public static func estimate(_ input: SleepInput) -> SleepResult {
        let window = window(input.night, input.calendar)
        let required = requiredRange(input.night, input.calendar)
        if input.now <= window.start { return .insufficient(.noCoverage) }
        let search = TimeRange(required.start, min(required.end, input.now))

        let coverage = input.coverage.compactMap { $0.clipped(to: search) }.merged()
        guard coverage.contains(where: { $0.overlaps(window) }) else { return .insufficient(.noCoverage) }
        let usage = normalise(input.usage, search)
        if usage.isEmpty { return .insufficient(.noActivity) }

        let schedule = usualSchedule(input.history)
        var candidates: [Candidate] = []
        for range in coverage {
            candidates += Self.candidates(in: range, usage, schedule, input.calendar)
        }
        candidates.removeAll { !window.contains($0.span.start + $0.span.duration / 2) }
        candidates.sort { $0.rank != $1.rank ? $0.rank > $1.rank : $0.span.start < $1.span.start }

        guard let best = candidates.first else { return .insufficient(.noLongInactivity) }
        // A quiet afternoon must not hide the fact that the phone was also unused all night.
        let unusedTooLong = candidates.contains { $0.asleep >= maxSleep }
        if unusedTooLong && (best.asleep >= maxSleep || !best.endKnown) { return .insufficient(.tooLongInactive) }
        if !best.endKnown && best.span.end == input.now { return .insufficient(.nightInProgress) }
        if !best.startKnown || !best.endKnown { return .insufficient(.partialCoverage) }
        // A quiet spell at an odd hour only counts if we know the usual hours held no sleep.
        if best.timing < unusualTiming,
            !coverage.contains(where: { $0.start <= window.start && $0.end >= best.span.end })
        {
            return .insufficient(.partialCoverage)
        }
        return score(input, best, candidates.dropFirst().first, usage, coverage, schedule)
    }

    // MARK: Finding candidates

    /// Clips to the search range and merges overlaps. A merged period is strong if any part was.
    private static func normalise(_ usage: [UsagePeriod], _ search: TimeRange) -> [UsagePeriod] {
        var out: [UsagePeriod] = []
        let clipped = usage.compactMap { u in u.range.clipped(to: search).map { UsagePeriod($0, strong: u.strong) } }
        for next in clipped.sorted(by: { $0.range.start < $1.range.start }) {
            if let last = out.last, next.range.start <= last.range.end {
                let joined = TimeRange(last.range.start, max(last.range.end, next.range.end))
                out[out.count - 1] = UsagePeriod(joined, strong: last.strong || next.strong)
            } else {
                out.append(next)
            }
        }
        return out
    }

    private static func candidates(
        in coverage: TimeRange, _ allUsage: [UsagePeriod], _ schedule: Schedule?, _ calendar: Calendar
    ) -> [Candidate] {
        let usage = allUsage.compactMap { u in u.range.clipped(to: coverage).map { UsagePeriod($0, strong: u.strong) } }
        // gaps[i] is followed by usage[i], so usage[i] always separates gaps[i] and gaps[i + 1].
        var gaps: [Gap] = []
        var cursor = coverage.start
        var startKnown = false
        for u in usage {
            gaps.append(Gap(range: TimeRange(cursor, u.range.start), startKnown: startKnown, endKnown: true))
            cursor = u.range.end
            startKnown = true
        }
        gaps.append(Gap(range: TimeRange(cursor, coverage.end), startKnown: startKnown, endKnown: false))

        var used = [Bool](repeating: false, count: gaps.count)
        let order = gaps.indices.sorted {
            let (a, b) = (gaps[$0].range.duration, gaps[$1].range.duration)
            return a != b ? a > b : $0 < $1
        }
        var out: [Candidate] = []
        for anchor in order where !used[anchor] && gaps[anchor].range.duration >= minAnchor {
            var first = anchor
            var last = anchor
            while first > 0, !used[first - 1],
                canBridge(gaps[first - 1], usage[first - 1], farEdge: gaps[last].range.end, backwards: true, schedule, calendar)
            {
                first -= 1
            }
            while last < gaps.count - 1, !used[last + 1],
                canBridge(gaps[last + 1], usage[last], farEdge: gaps[first].range.start, backwards: false, schedule, calendar)
            {
                last += 1
            }
            for i in first...last { used[i] = true }
            let span = TimeRange(gaps[first].range.start, gaps[last].range.end)
            let candidate = Candidate(
                gaps: Array(gaps[first...last]),
                interruptions: Array(usage[first..<last]),
                span: span,
                timing: timing(span, schedule, calendar)
            )
            if candidate.asleep >= minSleep { out.append(candidate) }
        }
        return out
    }

    /// Whether a brief use of the phone was probably an interruption in one sleep, rather than the
    /// end or the beginning of it. `farEdge` is the opposite end of the block being extended.
    private static func canBridge(
        _ gap: Gap, _ between: UsagePeriod, farEdge: Millis, backwards: Bool, _ schedule: Schedule?, _ calendar: Calendar
    ) -> Bool {
        let used = between.range.duration
        let newEdge = backwards ? gap.range.start : gap.range.end
        let span = backwards ? farEdge - newEdge : newEdge - farEdge
        if span > maxBridgedSpan { return false }
        if !between.strong && used <= maxWeakInterruption { return gap.range.duration >= 30 * minuteMs }
        if used > maxStrongInterruption { return false }
        // Real use followed by silence that has not ended yet, or preceded by silence with no known
        // beginning, says nothing about whether the user was asleep on the other side.
        if !gap.startKnown || !gap.endKnown { return false }
        // An evening away from the phone followed by one last check looks like an interruption, so
        // extending backwards needs stronger evidence than extending forwards.
        if gap.range.duration < (backwards ? 120 : 90) * minuteMs { return false }
        // Without a known schedule, a quiet evening must still not be joined to the night.
        guard let usual = backwards ? schedule?.bed ?? typicalBedtime : schedule?.wake else { return true }
        let oldEdge = backwards ? between.range.end : between.range.start
        return ClockTime.distance(ClockTime.minuteOfDay(newEdge, calendar), usual)
            <= ClockTime.distance(ClockTime.minuteOfDay(oldEdge, calendar), usual)
    }

    private static func usualSchedule(_ history: [HistoryNight]) -> Schedule? {
        guard history.count >= minHistory,
            let bed = ClockTime.medoid(history.map { ($0.bedMinute, $0.weight) }),
            let wake = ClockTime.medoid(history.map { ($0.wakeMinute, $0.weight) })
        else { return nil }
        return Schedule(bed: bed, wake: wake)
    }

    /// 1 when the middle of the period is at the expected time, falling to 0 six hours away.
    private static func timing(_ span: TimeRange, _ schedule: Schedule?, _ calendar: Calendar) -> Double {
        let middle = ClockTime.minuteOfDay(span.start + span.duration / 2, calendar)
        let distance = ClockTime.distance(middle, schedule?.midpoint ?? defaultMidpoint)
        return max(0, 1 - Double(distance) / 360)
    }

    private static let plausibility: [(hours: Double, value: Double)] = [
        (3, 0.35), (5, 0.75), (6.5, 1), (10, 1), (12, 0.6), (16, 0),
    ]

    private static func durationPlausibility(_ duration: Millis) -> Double {
        let hours = Double(duration) / Double(hourMs)
        guard hours >= plausibility.first!.hours, hours < plausibility.last!.hours else { return 0 }
        let i = plausibility.lastIndex { $0.hours <= hours }!
        let (a, b) = (plausibility[i], plausibility[i + 1])
        return a.value + (b.value - a.value) * (hours - a.hours) / (b.hours - a.hours)
    }

    // MARK: Confidence

    private static func score(
        _ input: SleepInput, _ best: Candidate, _ runnerUp: Candidate?, _ usage: [UsagePeriod],
        _ coverage: [TimeRange], _ schedule: Schedule?
    ) -> SleepResult {
        let span = best.span
        var factors: [Factor] = []
        func add(_ code: FactorCode, _ points: Int) { factors.append(Factor(code: code, points: points)) }

        add(.inactivityLength, roundHalfUp(25 * best.plausibility))

        let margin = coverage.contains { $0.start <= span.start - hourMs && $0.end >= span.end + hourMs }
        if margin { add(.continuousData, 20) } else { add(.limitedDataMargin, 10) }

        if input.hasScreenEvents { add(.screenEvents, 10) } else { add(.noScreenEvents, 0) }

        let morning = TimeRange(span.end, span.end + 30 * minuteMs)
        if usage.contains(where: { $0.strong && $0.range.overlaps(morning) }) {
            add(.morningActivity, 15)
        } else {
            add(.weakMorningActivity, 7)
        }

        let evening = TimeRange(span.start - hourMs, span.start)
        if usage.contains(where: { $0.strong && $0.range.overlaps(evening) }) { add(.eveningActivity, 10) }

        if best.timing < unusualTiming {
            // Someone may well sleep by day, but not if their schedule says otherwise, and a few
            // quiet hours by day are more likely to be work.
            add(.unusualTime, schedule != nil || best.asleep < shortSleep ? -25 : -10)
        } else if schedule != nil {
            add(.matchesUsualSchedule, roundHalfUp(15 * best.timing))
        } else {
            add(.typicalNightHours, roundHalfUp(8 * best.timing))
        }

        if input.chargingSamples.contains(where: span.contains) { add(.charging, 5) }

        if !best.interruptions.isEmpty {
            add(.interruptions, -min(24, best.interruptions.reduce(0) { $0 + ($1.strong ? 6 : 2) }))
        }
        if input.clockChanges.contains(where: span.contains) { add(.clockChanged, -15) }
        if input.deviceOff.contains(where: { $0.overlaps(span) }) { add(.deviceOff, -10) }
        if let runnerUp, runnerUp.rank >= 0.8 * best.rank { add(.competingPeriod, -12) }

        let raw = min(100, max(0, factors.reduce(0) { $0 + $1.points }))
        let total = min(raw, input.source.maxScore)
        if total < raw { add(.sourceLimit, total - raw) }

        let confidence: Confidence
        switch total {
        case 75...: confidence = .high
        case 50...: confidence = .medium
        case 30...: confidence = .low
        default: return .insufficient(.weakEvidence)
        }
        var longest = best.gaps[0].range
        for gap in best.gaps where gap.range.duration > longest.duration { longest = gap.range }
        return .estimated(
            SleepEstimate(
                bedtime: span.start, wakeTime: span.end, sleepDuration: best.asleep,
                interruptions: best.interruptions.map(\.range), longestInactivity: longest,
                score: total, confidence: confidence, factors: factors
            )
        )
    }
}
