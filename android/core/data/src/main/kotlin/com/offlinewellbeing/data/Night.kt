package com.offlinewellbeing.data

import com.offlinewellbeing.engine.ClockTime
import com.offlinewellbeing.engine.Confidence
import com.offlinewellbeing.engine.Factor
import com.offlinewellbeing.engine.FactorCode
import com.offlinewellbeing.engine.InsufficientReason
import com.offlinewellbeing.engine.Interval
import com.offlinewellbeing.engine.SleepNight
import com.offlinewellbeing.engine.SleepResult
import java.time.LocalDate
import java.time.ZoneId

/** One night as the user sees it. A correction by the user always wins over an estimate. */
data class Night(
    val date: LocalDate,
    /** Where the night was spent, so travelling later does not move past bedtimes. */
    val zone: ZoneId,
    /** Null when nothing was monitored and the user entered the night by hand. */
    val result: SleepResult?,
    val correction: Interval?,
) {
    val estimate: SleepResult.Estimated? get() = result as? SleepResult.Estimated
    val times: Interval? get() = correction ?: estimate?.let { Interval(it.bedtime, it.wakeTime) }
    val duration: Long? get() = correction?.duration ?: estimate?.sleepDuration

    /** For averages and learning. Null for a mere guess, which would distort both. */
    fun toSleepNight(): SleepNight? {
        if (correction == null && estimate?.confidence == Confidence.LOW) return null
        val times = times ?: return null
        return SleepNight(
            date = date,
            bedMinute = ClockTime.minuteOfDay(times.start, zone),
            wakeMinute = ClockTime.minuteOfDay(times.end, zone),
            sleepDuration = duration ?: return null,
        )
    }
}

internal fun mergeNights(nights: List<NightRow>, corrections: List<CorrectionRow>): List<Night> {
    val estimates = nights.associateBy { it.date }
    val corrected = corrections.associateBy { it.date }
    return (estimates.keys + corrected.keys).sortedDescending().map { date ->
        val row = estimates[date]
        val correction = corrected[date]
        Night(
            date = LocalDate.parse(date),
            zone = ZoneId.of(correction?.zone ?: row!!.zone),
            result = row?.toResult(),
            correction = correction?.let { Interval(it.bedtime, it.wakeTime) },
        )
    }
}

internal fun SleepResult.toRow(date: LocalDate, zone: ZoneId, settled: Boolean): NightRow {
    val e = this as? SleepResult.Estimated
    return NightRow(
        date = date.toString(),
        zone = zone.id,
        bedtime = e?.bedtime,
        wakeTime = e?.wakeTime,
        sleepDuration = e?.sleepDuration,
        longestStart = e?.longestInactivity?.start,
        longestEnd = e?.longestInactivity?.end,
        score = e?.score,
        confidence = e?.confidence?.name,
        reason = (this as? SleepResult.Insufficient)?.reason?.name,
        factors = e?.factors.orEmpty().joinToString(",") { "${it.code}:${it.points}" },
        interruptions = e?.interruptions.orEmpty().joinToString(",") { "${it.start}:${it.end}" },
        settled = settled,
    )
}

private fun NightRow.toResult(): SleepResult {
    reason?.let { return SleepResult.Insufficient(InsufficientReason.valueOf(it)) }
    fun pairs(text: String) = text.split(',').filter(String::isNotEmpty).map { it.substringBefore(':') to it.substringAfter(':') }
    return SleepResult.Estimated(
        bedtime = bedtime!!,
        wakeTime = wakeTime!!,
        sleepDuration = sleepDuration!!,
        interruptions = pairs(interruptions).map { (start, end) -> Interval(start.toLong(), end.toLong()) },
        longestInactivity = Interval(longestStart!!, longestEnd!!),
        score = score!!,
        confidence = Confidence.valueOf(confidence!!),
        factors = pairs(factors).map { (code, points) -> Factor(FactorCode.valueOf(code), points.toInt()) },
    )
}
