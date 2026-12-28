package com.mazmk.sleepstory.features

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.mazmk.sleepstory.engine.ClockTime
import com.mazmk.sleepstory.engine.Confidence
import com.mazmk.sleepstory.engine.HOUR_MS
import com.mazmk.sleepstory.engine.Interval
import com.mazmk.sleepstory.engine.MINUTE_MS
import com.mazmk.sleepstory.engine.SleepNight
import com.mazmk.sleepstory.engine.SleepResult
import com.mazmk.sleepstory.engine.SleepStatistics
import com.mazmk.sleepstory.ui.Bar
import com.mazmk.sleepstory.ui.BarChart
import com.mazmk.sleepstory.ui.DialSpan
import com.mazmk.sleepstory.ui.Footnote
import com.mazmk.sleepstory.ui.Format
import com.mazmk.sleepstory.ui.InlineStat
import com.mazmk.sleepstory.ui.NightCard
import com.mazmk.sleepstory.ui.NightColors
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.SleepDial
import com.mazmk.sleepstory.ui.Stat
import com.mazmk.sleepstory.ui.StatTiles
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.isTextLarge
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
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
        item { LoadContent(nights, model::refresh) { LatestNight(it, model.today, hasAccess, withDial = false, onNight = onNight) } }
        if (known.size >= 2) {
            item { SectionTitle(stringResource(R.string.hours_per_night)) }
            item { Panel { BarChart(known.take(14).reversed().map { it.toBar(format) }, MaterialTheme.dataColors.sleep) } }
        }
        SleepStatistics.of(known)?.let { s ->
            item { SectionTitle(stringResource(R.string.last_30_days)) }
            item {
                val colors = MaterialTheme.dataColors
                StatTiles(
                    listOfNotNull(
                        s.averageBedMinute?.let {
                            Stat(UiR.drawable.ic_sleep, colors.sleep, stringResource(R.string.average_bedtime), format.time(it))
                        },
                        s.averageWakeMinute?.let {
                            Stat(UiR.drawable.ic_wake, colors.wake, stringResource(R.string.average_wake), format.time(it))
                        },
                        s.bedVariation?.let { variation(it, stringResource(R.string.bed_variation), colors.sleep, format) },
                        s.wakeVariation?.let { variation(it, stringResource(R.string.wake_variation), colors.wake, format) },
                    ),
                )
            }
        }
        item { SectionTitle(stringResource(R.string.history)) }
        item { Panel { SleepCalendar(all, model.today, onNight) } }
        item { Footnote(stringResource(R.string.not_medical)) }
    }
}

private fun variation(minutes: Int, label: String, color: Color, format: Format) = Stat(
    UiR.drawable.ic_consistency,
    color,
    label,
    format.duration(minutes * MINUTE_MS),
    format.spokenDuration(minutes * MINUTE_MS),
)

internal fun SleepNight.toBar(format: Format) = Bar(
    label = date.dayOfMonth.toString(),
    value = sleepDuration,
    title = format.day(date),
    text = format.duration(sleepDuration),
    description = "${format.day(date)}: ${format.spokenDuration(sleepDuration)}",
)

@Composable
internal fun LatestNight(nights: List<Night>, today: LocalDate, hasAccess: Boolean, withDial: Boolean, onNight: (LocalDate) -> Unit) {
    // An older night must not pose as last night.
    val latest = nights.firstOrNull()?.takeIf { it.date >= today.minusDays(1) }
    if (latest != null) {
        val title = if (latest.date == today) stringResource(R.string.last_night) else rememberFormat().day(latest.date)
        NightCard(onClick = { onNight(latest.date) }) { NightSummary(latest, title, withDial) }
    } else if (hasAccess) {
        NightCard {
            Icon(painterResource(UiR.drawable.ic_night), contentDescription = null, Modifier.size(56.dp), tint = NightColors.moon)
            Text(stringResource(R.string.no_nights_yet), style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** The contents of a [NightCard]. */
@Composable
internal fun ColumnScope.NightSummary(night: Night, title: String?, withDial: Boolean) {
    val format = rememberFormat()
    val times = night.times
    val duration = night.duration
    if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = NightColors.muted)
    if (times == null || duration == null) {
        Text(stringResource(R.string.no_estimate), style = MaterialTheme.typography.headlineMedium)
        (night.result as? SleepResult.Insufficient)?.let {
            Text(stringResource(it.reason.text), style = MaterialTheme.typography.bodyLarge, color = NightColors.muted)
        }
        ConfidencePill(night)
        return
    }
    // Very large text would not fit inside the dial.
    if (withDial && !isTextLarge()) {
        val awake = if (night.correction == null) night.estimate?.interruptions.orEmpty() else emptyList()
        SleepDial(times.toDialSpan(night.zone), awake.map { it.toDialSpan(night.zone) }, Modifier.align(Alignment.CenterHorizontally)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepDuration(duration, format)
                ConfidencePill(night)
            }
        }
    } else {
        SleepDuration(duration, format)
        ConfidencePill(night)
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InlineStat(
            UiR.drawable.ic_sleep, NightColors.moon, stringResource(R.string.probable_bedtime), format.time(times.start, night.zone),
            labelColor = NightColors.muted,
        )
        InlineStat(
            UiR.drawable.ic_wake, NightColors.dawn, stringResource(R.string.probable_wake), format.time(times.end, night.zone),
            labelColor = NightColors.muted,
        )
    }
}

private fun Interval.toDialSpan(zone: ZoneId) = DialSpan(ClockTime.minuteOfDay(start, zone), (duration / MINUTE_MS).toInt())

@Composable
private fun SleepDuration(duration: Long, format: Format) {
    val spoken = stringResource(R.string.slept_about, format.spokenDuration(duration))
    Text(
        format.duration(duration),
        style = MaterialTheme.typography.headlineLarge,
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
    )
}

/** How sure the estimate is, as dots and in words. */
@Composable
private fun ConfidencePill(night: Night) {
    val level = when {
        night.correction != null -> null
        else -> when (night.estimate?.confidence) {
            Confidence.HIGH -> 3
            Confidence.MEDIUM -> 2
            Confidence.LOW -> 1
            null -> 0
        }
    }
    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.12f), contentColor = NightColors.content) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (level != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(3) { Surface(Modifier.size(6.dp), CircleShape, Color.White.copy(alpha = if (it < level) 1f else 0.3f)) {} }
                }
            }
            Text(stringResource(night.confidenceText), style = MaterialTheme.typography.labelMedium)
        }
    }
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
                    Box(Modifier.weight(1f)) { if (date != null) CalendarDay(date, byDate[date], date <= today, date == today, onNight) }
                }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, night: Night?, isPast: Boolean, isToday: Boolean, onNight: (LocalDate) -> Unit) {
    val format = rememberFormat()
    val duration = night?.duration
    val description = "${format.day(date)}: " +
        (duration?.let(format::spokenDuration) ?: stringResource(R.string.no_estimate))
    val colors = MaterialTheme.colorScheme
    val sleep = MaterialTheme.dataColors.sleep
    // The longer the night, the stronger the colour; the number says the same exactly.
    val strength = if (duration == null) 0f else ((duration.toFloat() / HOUR_MS - 4) / 5).coerceIn(0f, 1f) * 0.22f + 0.08f
    Column(
        Modifier.fillMaxWidth().padding(2.dp).heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(sleep.copy(alpha = strength))
            .then(if (isToday) Modifier.border(1.5.dp, sleep, MaterialTheme.shapes.small) else Modifier)
            .clickable(enabled = isPast) { onNight(date) }
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (isPast) onClick { onNight(date); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = if (isPast) colors.onSurface else colors.outline,
        )
        if (duration != null) {
            Text(format.hours(duration), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}
