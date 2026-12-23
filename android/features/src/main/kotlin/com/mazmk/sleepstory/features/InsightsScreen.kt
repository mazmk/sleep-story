package com.mazmk.sleepstory.features

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.data.Night
import com.mazmk.sleepstory.engine.ClockTime
import com.mazmk.sleepstory.engine.DailySummary
import com.mazmk.sleepstory.engine.Insight
import com.mazmk.sleepstory.engine.Insights
import com.mazmk.sleepstory.engine.Interval
import com.mazmk.sleepstory.engine.MINUTE_MS
import com.mazmk.sleepstory.engine.Regularity
import com.mazmk.sleepstory.engine.SleepStatistics
import com.mazmk.sleepstory.ui.Bar
import com.mazmk.sleepstory.ui.BarChart
import com.mazmk.sleepstory.ui.Format
import com.mazmk.sleepstory.ui.Metric
import com.mazmk.sleepstory.ui.MetricRow
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import kotlin.math.abs

private enum class Period(val days: Int, val label: Int) {
    DAY(1, R.string.period_day),
    WEEK(7, R.string.period_week),
    MONTH(30, R.string.period_month),
}

@Composable
fun InsightsScreen(model: WellbeingViewModel, padding: PaddingValues) {
    val format = rememberFormat()
    var period by rememberSaveable { mutableStateOf(Period.DAY) }
    val hasAccess by model.hasAccess.collectAsStateWithLifecycle()
    val labels by model.labels.collectAsStateWithLifecycle()
    val nights by model.nights.collectAsStateWithLifecycle()
    val month by remember { model.summaries(30) }.collectAsStateWithLifecycle(Load.Loading)
    val known = (nights as? Load.Ready)?.value.orEmpty()

    ScreenList(padding) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Period.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = period == option,
                        onClick = { period = option },
                        shape = SegmentedButtonDefaults.itemShape(index, Period.entries.size),
                    ) { Text(stringResource(option.label)) }
                }
            }
        }
        if (!hasAccess) item { AccessNotice() }
        item { LoadContent(month, model::refresh) {} }
        val summaries = (month as? Load.Ready)?.value ?: return@ScreenList
        if (period == Period.DAY) {
            dayInsights(summaries, known, model.today).forEach { item { Text(sentence(it, labels, format)) } }
            if (summaries.isEmpty() && known.isEmpty()) item { Text(stringResource(R.string.insights_empty)) }
        } else {
            report(period, summaries, known, labels, format)
        }
    }
}

private fun dayInsights(days: Map<LocalDate, DailySummary>, nights: List<Night>, today: LocalDate): List<Insight> = buildList {
    days[today]?.let { addAll(Insights.forDay(it, days.filterKeys { d -> d < today }.values.toList().takeLast(7))) }
    nights.firstOrNull { it.date == today }?.let { night ->
        night.duration?.let { add(Insight.LastNight(it, night.estimate?.confidence)) }
        lateUse(night, nights.filter { it.date < today }.take(28), days)?.let(::add)
    }
    addAll(Insights.forSleep(nights.mapNotNull(Night::toSleepNight)))
}

private fun lateUse(night: Night, earlier: List<Night>, days: Map<LocalDate, DailySummary>): Insight? {
    val bedtime = night.times?.start ?: return null
    val usual = SleepStatistics.of(earlier.mapNotNull(Night::toSleepNight))
        ?.takeIf { it.nights >= SleepStatistics.MIN_NIGHTS }?.averageBedMinute ?: return null
    val late = ClockTime.signedDifference(from = usual, to = ClockTime.minuteOfDay(bedtime, night.zone))
    val usage = listOfNotNull(days[night.date.minusDays(1)], days[night.date])
        .flatMap { it.apps }.flatMap { it.sessions }.map { it.interval }
    return Insights.useAfterBedtime(usage, bedtime - late * MINUTE_MS, bedtime)
}

private fun LazyListScope.report(
    period: Period,
    all: Map<LocalDate, DailySummary>,
    nights: List<Night>,
    labels: Map<String, String>,
    format: Format,
) {
    val days = all.entries.toList().takeLast(period.days)
    val slept = nights.take(period.days).mapNotNull(Night::toSleepNight)
    if (days.isEmpty() && slept.isEmpty()) {
        item { Text(stringResource(R.string.insights_empty)) }
        return
    }
    if (days.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.screen_time)) }
        item {
            val average = days.sumOf { it.value.timeOnPhone } / days.size
            MetricRow {
                Metric(stringResource(R.string.daily_average), format.duration(average), spoken = format.spokenDuration(average))
                Metric(stringResource(R.string.days_recorded), days.size.toString())
            }
        }
        item {
            BarChart(
                days.map { (date, s) ->
                    Bar(date.dayOfMonth.toString(), s.timeOnPhone, "${format.day(date)}: ${format.spokenDuration(s.timeOnPhone)}")
                },
            )
        }
        item { SectionTitle(stringResource(R.string.most_used)) }
        days.flatMap { it.value.apps }.groupBy { it.packageName }
            .map { (app, usage) -> app to usage.sumOf { it.total } }
            .sortedByDescending { it.second }.take(5)
            .forEach { (app, total) -> item(app) { ValueRow(labels[app] ?: app, format.duration(total)) } }
    }
    SleepStatistics.of(slept)?.let { s ->
        item { SectionTitle(stringResource(R.string.section_sleep)) }
        item {
            MetricRow {
                Metric(
                    stringResource(R.string.average_sleep),
                    format.duration(s.averageDuration),
                    spoken = format.spokenDuration(s.averageDuration),
                )
                s.averageBedMinute?.let { Metric(stringResource(R.string.average_bedtime), format.time(it)) }
                s.averageWakeMinute?.let { Metric(stringResource(R.string.average_wake), format.time(it)) }
                s.consistency?.let { Metric(stringResource(R.string.consistency), stringResource(R.string.percent, it)) }
            }
        }
        val beforeBed = screenUseBeforeBed(all, nights.take(period.days))
        if (beforeBed != null) {
            item {
                Metric(
                    stringResource(R.string.before_bed),
                    format.duration(beforeBed),
                    spoken = format.spokenDuration(beforeBed),
                )
            }
        }
        item {
            BarChart(
                slept.reversed().map {
                    Bar(it.date.dayOfMonth.toString(), it.sleepDuration, "${format.day(it.date)}: ${format.spokenDuration(it.sleepDuration)}")
                },
            )
        }
    }
}

/** Average app use in the two hours before going to sleep, over nights whose evening was recorded. */
internal fun screenUseBeforeBed(days: Map<LocalDate, DailySummary>, nights: List<Night>): Long? {
    val totals = nights.mapNotNull { night ->
        val bedtime = night.times?.start ?: return@mapNotNull null
        val evening = Interval(bedtime - 120 * MINUTE_MS, bedtime)
        val recorded = listOfNotNull(days[night.date.minusDays(1)], days[night.date])
        if (recorded.isEmpty()) return@mapNotNull null
        recorded.flatMap { it.apps }.flatMap { it.sessions }.mapNotNull { it.interval.clippedTo(evening) }.sumOf { it.duration }
    }
    return if (totals.isEmpty()) null else totals.sum() / totals.size
}

@Composable
private fun sentence(insight: Insight, labels: Map<String, String>, format: Format): String = when (insight) {
    is Insight.TimeOnPhone -> stringResource(R.string.insight_time, format.duration(insight.duration))
    is Insight.TimeComparedToAverage -> stringResource(
        if (insight.difference > 0) R.string.insight_more_than_usual else R.string.insight_less_than_usual,
        format.duration(abs(insight.difference)),
    )

    is Insight.TopApp -> stringResource(
        R.string.insight_top_app,
        labels[insight.packageName] ?: insight.packageName,
        format.duration(insight.duration),
    )

    is Insight.Unlocks -> pluralStringResource(R.plurals.insight_unlocks, insight.count, insight.count)
    is Insight.LastActivity -> stringResource(R.string.insight_last_activity, format.time(insight.timestamp))
    is Insight.LastNight -> stringResource(R.string.insight_last_night, format.duration(insight.duration))
    is Insight.BedtimeShift -> stringResource(
        if (insight.minutes > 0) R.string.insight_later_bedtime else R.string.insight_earlier_bedtime,
        format.duration(abs(insight.minutes) * MINUTE_MS),
    )

    is Insight.ScheduleRegularity -> stringResource(
        when (insight.regularity) {
            Regularity.REGULAR -> R.string.insight_regular
            Regularity.VARIABLE -> R.string.insight_variable
            Regularity.IRREGULAR -> R.string.insight_irregular
        },
    )

    is Insight.UseAfterUsualBedtime -> stringResource(R.string.insight_after_bedtime, format.duration(insight.duration))
}
