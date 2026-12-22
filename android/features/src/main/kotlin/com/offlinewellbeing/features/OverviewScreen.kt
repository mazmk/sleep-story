package com.offlinewellbeing.features

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offlinewellbeing.data.Night
import com.offlinewellbeing.engine.SleepStatistics
import com.offlinewellbeing.ui.Metric
import com.offlinewellbeing.ui.MetricRow
import com.offlinewellbeing.ui.ScreenList
import com.offlinewellbeing.ui.SectionTitle
import com.offlinewellbeing.ui.rememberFormat
import java.time.LocalDate

@Composable
fun OverviewScreen(
    model: WellbeingViewModel,
    padding: PaddingValues,
    onNight: (LocalDate) -> Unit,
    onApp: (String, LocalDate) -> Unit,
) {
    val format = rememberFormat()
    val hasAccess by model.hasAccess.collectAsStateWithLifecycle()
    val nights by model.nights.collectAsStateWithLifecycle()
    val labels by model.labels.collectAsStateWithLifecycle()
    val today = model.today
    val day by remember(today) { model.day(today) }.collectAsStateWithLifecycle(Load.Loading)

    ScreenList(padding) {
        item { SectionTitle(stringResource(R.string.last_night)) }
        if (!hasAccess) item { AccessNotice() }
        item {
            LoadContent(nights, model::refresh) { all ->
                LatestNight(all, today, hasAccess, onNight)
            }
        }
        (nights as? Load.Ready)?.value?.let { all ->
            SleepStatistics.of(all.take(7).mapNotNull(Night::toSleepNight))?.let { s ->
                item {
                    MetricRow {
                        Metric(
                            stringResource(R.string.consistency),
                            s.consistency?.let { stringResource(R.string.percent, it) } ?: stringResource(R.string.after_three_nights),
                        )
                        Metric(
                            stringResource(R.string.average_sleep),
                            format.duration(s.averageDuration),
                            spoken = format.spokenDuration(s.averageDuration),
                        )
                    }
                }
            }
        }
        item { SectionTitle(stringResource(R.string.today)) }
        item {
            LoadContent(day, model::refresh) { detail ->
                val summary = detail.summary
                if (summary.timeOnPhone == 0L) {
                    Text(
                        stringResource(if (hasAccess) R.string.no_use_yet else R.string.use_needs_access),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    MetricRow {
                        Metric(
                            stringResource(if (summary.screenTime != null) R.string.screen_time else R.string.app_time),
                            format.duration(summary.timeOnPhone),
                            spoken = format.spokenDuration(summary.timeOnPhone),
                        )
                        summary.unlocks?.let { Metric(stringResource(R.string.unlocks), it.toString()) }
                        summary.lastActivity?.let { Metric(stringResource(R.string.last_activity), format.time(it)) }
                    }
                }
            }
        }
        (day as? Load.Ready)?.value?.summary?.apps?.take(3)?.forEach { app ->
            item(app.packageName) {
                ValueRow(
                    title = labels[app.packageName] ?: app.packageName,
                    value = format.duration(app.total),
                    modifier = Modifier.clickable { onApp(app.packageName, today) },
                    leading = { AppIcon(model, app.packageName) },
                )
            }
        }
    }
}
