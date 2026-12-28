package com.mazmk.sleepstory.features

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.mazmk.sleepstory.ui.BarChart
import com.mazmk.sleepstory.ui.EmptyState
import com.mazmk.sleepstory.ui.Format
import com.mazmk.sleepstory.ui.IconBadge
import com.mazmk.sleepstory.ui.InlineStat
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.Stat
import com.mazmk.sleepstory.ui.StatTiles
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import kotlin.math.abs
import com.mazmk.sleepstory.ui.R as UiR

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
            val insights = dayInsights(summaries, known, model.today)
            insights.forEach { item { InsightCard(it, labels, format) } }
            if (insights.isEmpty()) item { Panel { EmptyState(UiR.drawable.ic_idea, stringResource(R.string.insights_empty)) } }
        } else {
            report(model, period, summaries, known, labels, format)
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
    model: WellbeingViewModel,
    period: Period,
    all: Map<LocalDate, DailySummary>,
    nights: List<Night>,
    labels: Map<String, String>,
    format: Format,
) {
    val days = all.entries.toList().takeLast(period.days)
    val slept = nights.take(period.days).mapNotNull(Night::toSleepNight)
    if (days.isEmpty() && slept.isEmpty()) {
        item { Panel { EmptyState(UiR.drawable.ic_idea, stringResource(R.string.insights_empty)) } }
        return
    }
    if (days.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.screen_time)) }
        item {
            val average = days.sumOf { it.value.timeOnPhone } / days.size
            StatTiles(
                listOf(
                    Stat(
                        UiR.drawable.ic_phone,
                        MaterialTheme.dataColors.phone,
                        stringResource(R.string.daily_average),
                        format.duration(average),
                        format.spokenDuration(average),
                    ),
                    Stat(UiR.drawable.ic_storage, MaterialTheme.dataColors.system, stringResource(R.string.days_recorded), days.size.toString()),
                ),
            )
        }
        item { Panel { BarChart(days.map { (date, s) -> dayBar(date, s.timeOnPhone, format) }, MaterialTheme.dataColors.phone) } }
        val apps = days.flatMap { it.value.apps }.groupBy { it.packageName }
            .map { (app, usage) -> app to usage.sumOf { it.total } }
            .sortedByDescending { it.second }.take(5)
        if (apps.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.most_used)) }
            item {
                ListPanel { apps.forEach { (app, total) -> AppRow(model, app, labels[app] ?: app, total, apps.first().second) } }
            }
        }
    }
    SleepStatistics.of(slept)?.let { s ->
        item { SectionTitle(stringResource(R.string.section_sleep)) }
        val beforeBed = screenUseBeforeBed(all, nights.take(period.days))
        item {
            val colors = MaterialTheme.dataColors
            StatTiles(
                listOfNotNull(
                    Stat(
                        UiR.drawable.ic_longest,
                        colors.sleep,
                        stringResource(R.string.average_sleep),
                        format.duration(s.averageDuration),
                        format.spokenDuration(s.averageDuration),
                    ),
                    s.consistency?.let {
                        Stat(UiR.drawable.ic_consistency, colors.system, stringResource(R.string.schedule_consistency), stringResource(R.string.percent, it))
                    },
                    s.averageBedMinute?.let {
                        Stat(UiR.drawable.ic_sleep, colors.sleep, stringResource(R.string.average_bedtime), format.time(it))
                    },
                    s.averageWakeMinute?.let {
                        Stat(UiR.drawable.ic_wake, colors.wake, stringResource(R.string.average_wake), format.time(it))
                    },
                ),
            )
        }
        item { Panel { BarChart(slept.reversed().map { it.toBar(format) }, MaterialTheme.dataColors.sleep) } }
        if (beforeBed != null) {
            item {
                Panel {
                    InlineStat(
                        UiR.drawable.ic_phone,
                        MaterialTheme.dataColors.phone,
                        stringResource(R.string.before_bed),
                        format.duration(beforeBed),
                        spoken = format.spokenDuration(beforeBed),
                    )
                }
            }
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
private fun InsightCard(insight: Insight, labels: Map<String, String>, format: Format) {
    val (icon, color) = insight.look()
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, color, size = 48.dp)
            Text(sentence(insight, labels, format), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Insight.look(): Pair<Int, Color> = with(MaterialTheme.dataColors) {
    when (this@look) {
        is Insight.TimeOnPhone -> UiR.drawable.ic_phone to phone
        is Insight.TimeComparedToAverage -> (if (difference > 0) UiR.drawable.ic_trend_up else UiR.drawable.ic_trend_down) to phone
        is Insight.TopApp -> UiR.drawable.ic_most_used to phone
        is Insight.Unlocks -> UiR.drawable.ic_unlock to phone
        is Insight.LastActivity -> UiR.drawable.ic_clock to system
        is Insight.LastNight -> UiR.drawable.ic_sleep to sleep
        is Insight.BedtimeShift -> (if (minutes > 0) UiR.drawable.ic_trend_up else UiR.drawable.ic_trend_down) to sleep
        is Insight.ScheduleRegularity -> UiR.drawable.ic_consistency to sleep
        is Insight.UseAfterUsualBedtime -> UiR.drawable.ic_night to wake
    }
}

@Composable
private fun sentence(insight: Insight, labels: Map<String, String>, format: Format): AnnotatedString = when (insight) {
    is Insight.TimeOnPhone -> emphasized(R.string.insight_time, format.duration(insight.duration))
    is Insight.TimeComparedToAverage -> emphasized(
        if (insight.difference > 0) R.string.insight_more_than_usual else R.string.insight_less_than_usual,
        format.duration(abs(insight.difference)),
    )

    is Insight.TopApp -> emphasized(
        R.string.insight_top_app,
        labels[insight.packageName] ?: insight.packageName,
        format.duration(insight.duration),
    )

    is Insight.Unlocks ->
        emphasize(pluralStringResource(R.plurals.insight_unlocks, insight.count, insight.count), listOf(insight.count.toString()))

    is Insight.LastActivity -> emphasized(R.string.insight_last_activity, format.time(insight.timestamp))
    is Insight.LastNight -> emphasized(R.string.insight_last_night, format.duration(insight.duration))
    is Insight.BedtimeShift -> emphasized(
        if (insight.minutes > 0) R.string.insight_later_bedtime else R.string.insight_earlier_bedtime,
        format.duration(abs(insight.minutes) * MINUTE_MS),
    )

    is Insight.ScheduleRegularity -> emphasized(
        when (insight.regularity) {
            Regularity.REGULAR -> R.string.insight_regular
            Regularity.VARIABLE -> R.string.insight_variable
            Regularity.IRREGULAR -> R.string.insight_irregular
        },
    )

    is Insight.UseAfterUsualBedtime -> emphasized(R.string.insight_after_bedtime, format.duration(insight.duration))
}

@Composable
private fun emphasized(@StringRes text: Int, vararg values: String) = emphasize(stringResource(text, *values), values.asList())

/** The sentence with its values in bold, so that they can be picked out at a glance. */
private fun emphasize(sentence: String, values: List<String>) = buildAnnotatedString {
    append(sentence)
    values.forEach { value ->
        val start = sentence.indexOf(value)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + value.length)
    }
}
