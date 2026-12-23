package com.mazmk.sleepstory.features

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.data.Night
import com.mazmk.sleepstory.engine.MINUTE_MS
import com.mazmk.sleepstory.engine.SleepResult
import com.mazmk.sleepstory.engine.SleepStatistics
import com.mazmk.sleepstory.ui.Bar
import com.mazmk.sleepstory.ui.BarChart
import com.mazmk.sleepstory.ui.Metric
import com.mazmk.sleepstory.ui.MetricRow
import com.mazmk.sleepstory.ui.ProminentCard
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import com.mazmk.sleepstory.ui.R as UiR

@Composable
fun SleepScreen(model: WellbeingViewModel, padding: PaddingValues, onNight: (LocalDate) -> Unit) {
    val format = rememberFormat()
    val hasAccess by model.hasAccess.collectAsStateWithLifecycle()
    val nights by model.nights.collectAsStateWithLifecycle()
    val all = (nights as? Load.Ready)?.value.orEmpty()
    val known = all.take(30).mapNotNull(Night::toSleepNight)

    ScreenList(padding) {
        if (!hasAccess) item { AccessNotice() }
        item { LoadContent(nights, model::refresh) { LatestNight(it, model.today, hasAccess, onNight) } }
        SleepStatistics.of(known)?.let { s ->
            item { SectionTitle(stringResource(R.string.last_30_days)) }
            item {
                MetricRow {
                    s.averageBedMinute?.let { Metric(stringResource(R.string.average_bedtime), format.time(it)) }
                    s.averageWakeMinute?.let { Metric(stringResource(R.string.average_wake), format.time(it)) }
                    s.bedVariation?.let { Metric(stringResource(R.string.bed_variation), format.duration(it * MINUTE_MS)) }
                    s.wakeVariation?.let { Metric(stringResource(R.string.wake_variation), format.duration(it * MINUTE_MS)) }
                }
            }
            if (known.size >= 2) {
                item { SectionTitle(stringResource(R.string.hours_per_night)) }
                item {
                    BarChart(
                        known.take(14).reversed().map {
                            Bar(it.date.dayOfMonth.toString(), it.sleepDuration, "${format.day(it.date)}: ${format.spokenDuration(it.sleepDuration)}")
                        },
                    )
                }
            }
        }
        item { SectionTitle(stringResource(R.string.history)) }
        item { SleepCalendar(all, model.today, onNight) }
        item {
            Text(
                stringResource(R.string.not_medical),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun LatestNight(nights: List<Night>, today: LocalDate, hasAccess: Boolean, onNight: (LocalDate) -> Unit) {
    // An older night must not pose as last night.
    val latest = nights.firstOrNull()?.takeIf { it.date >= today.minusDays(1) }
    if (latest != null) {
        ProminentCard(onClick = { onNight(latest.date) }) { NightSummary(latest) }
    } else if (hasAccess) {
        ProminentCard { Text(stringResource(R.string.no_nights_yet)) }
    }
}

@Composable
internal fun NightSummary(night: Night) {
    val format = rememberFormat()
    val times = night.times
    val duration = night.duration
    if (times != null && duration != null) {
        val spoken = stringResource(R.string.slept_about, format.spokenDuration(duration))
        Text(
            format.duration(duration),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        )
        MetricRow {
            Metric(stringResource(R.string.probable_bedtime), format.time(times.start, night.zone))
            Metric(stringResource(R.string.probable_wake), format.time(times.end, night.zone))
        }
    } else {
        Text(stringResource(R.string.no_estimate), style = MaterialTheme.typography.headlineSmall)
        (night.result as? SleepResult.Insufficient)?.let { Text(stringResource(it.reason.text)) }
    }
    Text(stringResource(night.confidenceText), style = MaterialTheme.typography.labelLarge)
}

/** One month of nights. Every past date opens, so nights can also be entered by hand. */
@Composable
private fun SleepCalendar(nights: List<Night>, today: LocalDate, onNight: (LocalDate) -> Unit) {
    val format = rememberFormat()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)
    val byDate = nights.associateBy { it.date }
    val firstWeekday = WeekFields.of(format.locale).firstDayOfWeek
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                Icon(painterResource(UiR.drawable.ic_previous), stringResource(R.string.previous_month))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(format.month(month), style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = { monthText = month.plusMonths(1).toString() }, enabled = month < YearMonth.from(today)) {
                Icon(painterResource(UiR.drawable.ic_next), stringResource(R.string.next_month))
            }
        }
        Row(Modifier.clearAndSetSemantics {}) {
            for (i in 0L..6L) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        firstWeekday.plus(i).getDisplayName(TextStyle.NARROW, format.locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val blanks = Math.floorMod(month.atDay(1).dayOfWeek.value - firstWeekday.value, 7)
        val cells = List(blanks) { null } + (1..month.lengthOfMonth()).map(month::atDay)
        cells.chunked(7).forEach { week ->
            Row {
                week.forEach { date ->
                    Box(Modifier.weight(1f)) { if (date != null) CalendarDay(date, byDate[date], date <= today, onNight) }
                }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, night: Night?, isPast: Boolean, onNight: (LocalDate) -> Unit) {
    val format = rememberFormat()
    val duration = night?.duration
    val description = "${format.day(date)}: " +
        (duration?.let(format::spokenDuration) ?: stringResource(R.string.no_estimate))
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(enabled = isPast) { onNight(date) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (isPast) onClick { onNight(date); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val colors = MaterialTheme.colorScheme
        Text(date.dayOfMonth.toString(), color = if (isPast) colors.onSurface else colors.outline)
        Text(
            if (duration != null) format.hours(duration) else if (isPast) "–" else "",
            style = MaterialTheme.typography.labelSmall,
            color = if (duration != null) colors.primary else colors.onSurfaceVariant,
        )
    }
}
