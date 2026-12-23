package com.mazmk.sleepstory.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.data.Night
import com.mazmk.sleepstory.engine.ClockTime
import com.mazmk.sleepstory.engine.HOUR_MS
import com.mazmk.sleepstory.engine.Interval
import com.mazmk.sleepstory.engine.SleepEstimator
import com.mazmk.sleepstory.ui.Metric
import com.mazmk.sleepstory.ui.MetricRow
import com.mazmk.sleepstory.ui.ProminentCard
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun NightScreen(model: WellbeingViewModel, date: LocalDate, padding: PaddingValues) {
    val nights by model.nights.collectAsStateWithLifecycle()
    val labels by model.labels.collectAsStateWithLifecycle()
    val format = rememberFormat()
    var isEditing by rememberSaveable { mutableStateOf(false) }
    val night = (nights as? Load.Ready)?.value?.firstOrNull { it.date == date }
    val zone = night?.zone ?: ZoneId.systemDefault()
    val shown = night?.times?.let { Interval(it.start - 2 * HOUR_MS, it.end + 2 * HOUR_MS) } ?: SleepEstimator.window(date, zone)
    val activity by remember(shown) { model.activity(shown) }.collectAsStateWithLifecycle(Load.Loading)

    ScreenList(padding) {
        item {
            LoadContent(nights, model::refresh) {
                ProminentCard { if (night != null) NightSummary(night) else Text(stringResource(R.string.reason_no_coverage)) }
            }
        }
        item {
            MetricRow {
                FilledTonalButton(onClick = { isEditing = true }) {
                    Text(stringResource(if (night?.times == null) R.string.enter_night else R.string.correct_times))
                }
                if (night?.correction != null) {
                    OutlinedButton(onClick = { model.removeCorrection(date) }) { Text(stringResource(R.string.use_estimate)) }
                }
            }
        }
        night?.estimate?.let { estimate ->
            item { SectionTitle(stringResource(R.string.why_this_estimate)) }
            estimate.factors.forEach { factor ->
                item(factor.code) {
                    ValueRow(stringResource(factor.code.text), if (factor.points > 0) "+${factor.points}" else "${factor.points}")
                }
            }
            item {
                Text(
                    stringResource(R.string.score_explanation, estimate.score),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                MetricRow {
                    Metric(
                        stringResource(R.string.longest_quiet),
                        format.duration(estimate.longestInactivity.duration),
                        spoken = format.spokenDuration(estimate.longestInactivity.duration),
                    )
                    Metric(stringResource(R.string.interruptions), estimate.interruptions.size.toString())
                }
            }
        }
        item { SectionTitle(stringResource(R.string.recorded_that_night)) }
        when (val load = activity) {
            is Load.Ready -> {
                val entries = timelineEntries(load.value, night?.times)
                if (entries.isEmpty()) item { Text(stringResource(R.string.nothing_recorded)) }
                entries.forEach { item { TimelineEntryRow(it, labels, zone) } }
            }

            else -> item { LoadContent(load, model::refresh) {} }
        }
    }
    if (isEditing) {
        NightEditor(date, night, zone, onDismiss = { isEditing = false }) {
            model.correct(date, it)
            isEditing = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightEditor(date: LocalDate, night: Night?, zone: ZoneId, onDismiss: () -> Unit, onSave: (Interval) -> Unit) {
    val bedMinute = night?.times?.let { ClockTime.minuteOfDay(it.start, zone) } ?: (23 * 60)
    val wakeMinute = night?.times?.let { ClockTime.minuteOfDay(it.end, zone) } ?: (7 * 60)
    val bed = rememberTimePickerState(bedMinute / 60, bedMinute % 60)
    val wake = rememberTimePickerState(wakeMinute / 60, wakeMinute % 60)
    val times = correctedTimes(date, bed.hour * 60 + bed.minute, wake.hour * 60 + wake.minute, zone)
    val isValid = times != null && times.end <= System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.correct_times)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.went_to_sleep), style = MaterialTheme.typography.labelLarge)
                TimeInput(bed)
                Text(stringResource(R.string.woke_up), style = MaterialTheme.typography.labelLarge)
                TimeInput(wake)
                Text(
                    stringResource(if (isValid) R.string.correction_hint else R.string.correction_invalid),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { times?.let(onSave) }, enabled = isValid) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Waking up is on [date]; going to sleep is the last such time before it, today or the day before. */
internal fun correctedTimes(date: LocalDate, bedMinute: Int, wakeMinute: Int, zone: ZoneId): Interval? {
    if (bedMinute == wakeMinute) return null
    val bedDate = if (bedMinute < wakeMinute) date else date.minusDays(1)
    fun at(day: LocalDate, minute: Int) = day.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
    val start = at(bedDate, bedMinute)
    val end = at(date, wakeMinute)
    return if (end > start && end - start <= 20 * HOUR_MS) Interval(start, end) else null
}
