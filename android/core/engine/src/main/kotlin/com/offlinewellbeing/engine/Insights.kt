package com.offlinewellbeing.engine

/** An observation backed by recorded data. The UI owns the wording. */
sealed interface Insight {
    data class TimeOnPhone(val duration: Long) : Insight
    data class TimeComparedToAverage(val difference: Long) : Insight
    data class TopApp(val packageName: String, val duration: Long) : Insight
    data class Unlocks(val count: Int) : Insight
    data class LastActivity(val timestamp: Long) : Insight
    data class LastNight(val duration: Long, val confidence: Confidence?) : Insight
    data class BedtimeShift(val minutes: Int) : Insight
    data class ScheduleRegularity(val regularity: Regularity, val nights: Int) : Insight
    data class UseAfterUsualBedtime(val duration: Long) : Insight
}

object Insights {
    private const val NOTABLE_SHIFT_MINUTES = 20
    private const val NOTABLE_DIFFERENCE = 15 * MINUTE_MS
    private const val NOTABLE_LATE_USE = 5 * MINUTE_MS

    fun forDay(today: DailySummary, previousDays: List<DailySummary>): List<Insight> = buildList {
        if (today.timeOnPhone > 0) add(Insight.TimeOnPhone(today.timeOnPhone))
        if (previousDays.size >= 3) {
            val difference = today.timeOnPhone - previousDays.sumOf { it.timeOnPhone } / previousDays.size
            if (kotlin.math.abs(difference) >= NOTABLE_DIFFERENCE) add(Insight.TimeComparedToAverage(difference))
        }
        today.apps.firstOrNull()?.let { add(Insight.TopApp(it.packageName, it.total)) }
        today.unlocks?.takeIf { it > 0 }?.let { add(Insight.Unlocks(it)) }
        today.lastActivity?.let { add(Insight.LastActivity(it)) }
    }

    /** @param nights known nights, newest first. */
    fun forSleep(nights: List<SleepNight>): List<Insight> = buildList {
        SleepStatistics.bedtimeShift(earlier = nights.drop(7).take(7), recent = nights.take(7))
            ?.takeIf { kotlin.math.abs(it) >= NOTABLE_SHIFT_MINUTES }
            ?.let { add(Insight.BedtimeShift(it)) }
        val week = SleepStatistics.of(nights.take(7))
        week?.regularity?.let { add(Insight.ScheduleRegularity(it, week.nights)) }
    }

    /** Phone use between the usual bedtime and the moment the user probably fell asleep. */
    fun useAfterBedtime(usage: List<Interval>, usualBedtime: Long, bedtime: Long): Insight.UseAfterUsualBedtime? {
        if (bedtime <= usualBedtime) return null
        val late = Interval(usualBedtime, bedtime)
        val total = usage.mapNotNull { it.clippedTo(late) }.merged().sumOf { it.duration }
        return if (total >= NOTABLE_LATE_USE) Insight.UseAfterUsualBedtime(total) else null
    }
}
