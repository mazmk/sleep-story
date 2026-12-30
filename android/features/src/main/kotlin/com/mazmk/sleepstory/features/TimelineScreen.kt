package com.mazmk.sleepstory.features

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.engine.DeviceActivity
import com.mazmk.sleepstory.engine.EndEvidence
import com.mazmk.sleepstory.engine.EventType
import com.mazmk.sleepstory.engine.Interval
import com.mazmk.sleepstory.engine.TimelineSegment
import com.mazmk.sleepstory.engine.TimelineState
import com.mazmk.sleepstory.ui.EmptyState
import com.mazmk.sleepstory.ui.IconBadge
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import java.time.ZoneId
import com.mazmk.sleepstory.ui.R as UiR

internal enum class EntryKind { SCREEN, APP, SLEEP, SYSTEM }

internal data class TimelineEntry(
    val timestamp: Long,
    val kind: EntryKind,
    val text: Int,
    val packageName: String? = null,
    val duration: Long? = null,
    /** True when we deduced this rather than being told by Android. */
    val inferred: Boolean = false,
)

/** What happened, in order: Android's own events plus the few things we deduce from them. */
internal fun timelineEntries(activity: DeviceActivity, sleep: Interval?): List<TimelineEntry> {
    val events = activity.events.mapNotNull { event ->
        val (kind, text) = when (event.type) {
            EventType.SCREEN_ON -> EntryKind.SCREEN to R.string.event_screen_on
            EventType.SCREEN_OFF -> EntryKind.SCREEN to R.string.event_screen_off
            EventType.UNLOCKED -> EntryKind.SCREEN to R.string.event_unlocked
            EventType.LOCKED -> EntryKind.SCREEN to R.string.event_locked
            EventType.SHUTDOWN -> EntryKind.SYSTEM to R.string.event_shutdown
            EventType.STARTUP -> EntryKind.SYSTEM to R.string.event_startup
            EventType.CLOCK_CHANGED -> EntryKind.SYSTEM to R.string.event_clock_changed
            // Sessions below cover apps; charging is only a sample, not an event.
            EventType.APP_FOREGROUND, EventType.APP_BACKGROUND, EventType.CHARGING_OBSERVED -> return@mapNotNull null
        }
        TimelineEntry(event.timestamp, kind, text)
    }
    val first = activity.events.firstOrNull()?.timestamp ?: return emptyList()
    val last = activity.events.last().timestamp
    val sessions = activity.sessions.filter { it.interval.start in first..last }.map {
        TimelineEntry(it.interval.start, EntryKind.APP, R.string.event_app_opened, it.packageName, it.interval.duration, false)
    }
    val slept = sleep?.let {
        listOf(
            TimelineEntry(it.start, EntryKind.SLEEP, R.string.event_probably_asleep, duration = it.duration, inferred = true),
            TimelineEntry(it.end, EntryKind.SLEEP, R.string.event_probably_awake, inferred = true),
        )
    }.orEmpty()
    return (events + sessions + slept).sortedWith(compareBy({ it.timestamp }, { it.kind == EntryKind.SLEEP }))
}

@Composable
fun TimelineScreen(model: WellbeingViewModel, padding: PaddingValues) {
    val today = model.today
    var dateText by rememberSaveable { mutableStateOf(today.toString()) }
    val date = LocalDate.parse(dateText)
    var filter by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    val hasAccess by model.hasAccess.collectAsStateWithLifecycle()
    val labels by model.labels.collectAsStateWithLifecycle()
    val day by remember(date) { model.day(date) }.collectAsStateWithLifecycle(Load.Loading)
    val activity by remember(date) { model.dayActivity(date) }.collectAsStateWithLifecycle(Load.Loading)

    ScreenList(padding) {
        item { DateBar(date, today) { dateText = it.toString() } }
        if (!hasAccess) item { AccessNotice() }
        item {
            LoadContent(day, model::refresh) { detail ->
                Panel {
                    if (detail.isMonitored) {
                        DayStrip(detail.bounds, detail.segments, hasLegend = true)
                    } else {
                        EmptyState(UiR.drawable.ic_timeline, stringResource(R.string.not_monitored))
                    }
                }
            }
        }
        val detail = (day as? Load.Ready)?.value ?: return@ScreenList
        if (!detail.isMonitored) return@ScreenList
        val all = (activity as? Load.Ready)?.value?.let { recorded ->
            timelineEntries(recorded, null) + detail.sleep.flatMap { s -> timelineEntries(recorded, s).filter { it.kind == EntryKind.SLEEP } }
        }.orEmpty().filter { detail.bounds.contains(it.timestamp) }.sortedBy { it.timestamp }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(null) + EntryKind.entries).forEach { kind ->
                    FilterChip(
                        filter == kind,
                        onClick = { filter = kind },
                        label = { Text(stringResource(kind.label)) },
                        shape = CircleShape,
                    )
                }
            }
        }
        val visible = all.filter { filter == null || it.kind == filter }
        if (visible.isEmpty()) item { EmptyState(UiR.drawable.ic_timeline, stringResource(R.string.nothing_recorded)) }
        timelineRows(visible, model, labels, ZoneId.systemDefault())
    }
}

private val EntryKind?.label: Int
    get() = when (this) {
        null -> R.string.filter_all
        EntryKind.SCREEN -> R.string.filter_screen
        EntryKind.APP -> R.string.filter_apps
        EntryKind.SLEEP -> R.string.filter_sleep
        EntryKind.SYSTEM -> R.string.filter_system
    }

/** Rows joined by a line, so that the order of events reads as one thread. */
internal fun LazyListScope.timelineRows(entries: List<TimelineEntry>, model: WellbeingViewModel, labels: Map<String, String>, zone: ZoneId) {
    entries.forEachIndexed { index, entry ->
        item { TimelineEntryRow(entry, isLast = index == entries.lastIndex, model, labels, zone) }
    }
}

@Composable
private fun TimelineEntryRow(entry: TimelineEntry, isLast: Boolean, model: WellbeingViewModel, labels: Map<String, String>, zone: ZoneId) {
    val format = rememberFormat()
    val app = entry.packageName?.let { labels[it] ?: it }
    val detail = listOfNotNull(
        entry.duration?.let(format::duration),
        if (entry.inferred) stringResource(R.string.inferred) else null,
    ).joinToString(" · ").ifEmpty { null }
    val line = MaterialTheme.colorScheme.outlineVariant
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).drawBehind {
            if (isLast) return@drawBehind
            // From below this row's icon to the next one, across the space between the rows.
            val x = 20.dp.toPx().let { if (isRtl) size.width - it else it }
            val half = 24.dp.toPx()
            drawLine(line, Offset(x, size.height / 2 + half), Offset(x, size.height + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        }.heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry.packageName != null) AppIcon(model, entry.packageName) else IconBadge(entry.icon, entry.color())
        Column(Modifier.weight(1f)) {
            Text(
                if (app != null) stringResource(entry.text, app) else stringResource(entry.text),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            format.time(entry.timestamp, zone),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val TimelineEntry.icon: Int
    get() = when (text) {
        R.string.event_locked -> UiR.drawable.ic_lock
        R.string.event_unlocked -> UiR.drawable.ic_unlock
        R.string.event_probably_asleep -> UiR.drawable.ic_sleep
        R.string.event_probably_awake -> UiR.drawable.ic_wake
        R.string.event_screen_off, R.string.event_shutdown, R.string.event_startup -> UiR.drawable.ic_power
        R.string.event_clock_changed -> UiR.drawable.ic_clock
        else -> UiR.drawable.ic_phone
    }

@Composable
private fun TimelineEntry.color(): Color = with(MaterialTheme.dataColors) {
    when (kind) {
        EntryKind.SCREEN, EntryKind.APP -> phone
        EntryKind.SLEEP -> if (text == R.string.event_probably_awake) wake else sleep
        EntryKind.SYSTEM -> system
    }
}

/** The day at a glance. The numbers and lists around it say the same in words, so this is hidden from screen readers. */
@Composable
internal fun DayStrip(bounds: Interval, segments: List<TimelineSegment>, hasLegend: Boolean) {
    val format = rememberFormat()
    val colors = TimelineState.entries.associateWith { it.color() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Canvas(Modifier.fillMaxWidth().height(if (hasLegend) 64.dp else 40.dp)) {
                segments.forEach { segment ->
                    val left = size.width * (segment.interval.start - bounds.start) / bounds.duration
                    val width = size.width * segment.interval.duration / bounds.duration
                    val x = if (isRtl) size.width - left - width else left
                    drawRect(colors.getValue(segment.state), Offset(x, 0f), Size(width, size.height))
                }
            }
        }
        Row {
            for (hour in 0 until 24 step 6) {
                Text(
                    format.hour(hour),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (hasLegend) {
            FlowRow(
                Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                segments.map { it.state }.distinct().sorted().forEach { state ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(Modifier.size(10.dp), CircleShape, colors.getValue(state)) {}
                        Text(stringResource(state.label), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineState.color(): Color {
    val data = MaterialTheme.dataColors
    val colors = MaterialTheme.colorScheme
    return when (this) {
        TimelineState.APP_USE -> data.phone
        TimelineState.SCREEN_ON -> data.phone.copy(alpha = 0.5f)
        TimelineState.SCREEN_OFF -> colors.outlineVariant
        TimelineState.INACTIVE -> colors.surfaceVariant
        TimelineState.SLEEP -> data.sleep
        TimelineState.UNKNOWN -> colors.surfaceContainerHigh
    }
}

private val TimelineState.label: Int
    get() = when (this) {
        TimelineState.APP_USE -> R.string.state_app_use
        TimelineState.SCREEN_ON -> R.string.state_screen_on
        TimelineState.SCREEN_OFF -> R.string.state_screen_off
        TimelineState.INACTIVE -> R.string.state_inactive
        TimelineState.SLEEP -> R.string.state_sleep
        TimelineState.UNKNOWN -> R.string.state_unknown
    }

internal val EndEvidence.text: Int
    get() = when (this) {
        EndEvidence.REPORTED -> R.string.end_reported
        EndEvidence.INFERRED_FROM_SCREEN_OFF -> R.string.end_screen_off
        EndEvidence.INFERRED_FROM_SHUTDOWN -> R.string.end_shutdown
        EndEvidence.INFERRED_FROM_NEXT_EVENT -> R.string.end_unknown
        EndEvidence.ONGOING -> R.string.end_ongoing
    }
