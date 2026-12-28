package com.mazmk.sleepstory.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.data.DayDetail
import com.mazmk.sleepstory.data.Night
import com.mazmk.sleepstory.engine.SleepStatistics
import com.mazmk.sleepstory.ui.BigNumber
import com.mazmk.sleepstory.ui.EmptyState
import com.mazmk.sleepstory.ui.Format
import com.mazmk.sleepstory.ui.InlineStat
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.Stat
import com.mazmk.sleepstory.ui.StatTiles
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import com.mazmk.sleepstory.ui.R as UiR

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
        if (!hasAccess) item { AccessNotice() }
        item {
            LoadContent(nights, model::refresh) { all ->
                LatestNight(all, today, hasAccess, withDial = true, onNight = onNight)
            }
        }
        (nights as? Load.Ready)?.value?.let { all ->
            SleepStatistics.of(all.take(7).mapNotNull(Night::toSleepNight))?.let { s ->
                item {
                    val colors = MaterialTheme.dataColors
                    StatTiles(
                        listOf(
                            Stat(
                                UiR.drawable.ic_sleep,
                                colors.sleep,
                                stringResource(R.string.average_sleep),
                                format.duration(s.averageDuration),
                                format.spokenDuration(s.averageDuration),
                            ),
                            Stat(
                                UiR.drawable.ic_consistency,
                                colors.system,
                                stringResource(R.string.consistency),
                                s.consistency?.let { stringResource(R.string.percent, it) } ?: stringResource(R.string.after_three_nights),
                            ),
                        ),
                    )
                }
            }
        }
        item { SectionTitle(stringResource(R.string.today)) }
        item {
            LoadContent(day, model::refresh) { detail ->
                val summary = detail.summary
                if (summary.timeOnPhone == 0L) {
                    Panel { EmptyState(UiR.drawable.ic_phone, stringResource(if (hasAccess) R.string.no_use_yet else R.string.use_needs_access)) }
                } else {
                    TodayPanel(detail, format)
                }
            }
        }
        (day as? Load.Ready)?.value?.summary?.apps?.take(3)?.takeIf { it.isNotEmpty() }?.let { apps ->
            item {
                ListPanel {
                    apps.forEach { app ->
                        AppRow(model, app.packageName, labels[app.packageName] ?: app.packageName, app.total, apps.first().total) {
                            onApp(app.packageName, today)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayPanel(detail: DayDetail, format: Format) {
    val summary = detail.summary
    val colors = MaterialTheme.dataColors
    Panel {
        BigNumber(
            stringResource(if (summary.screenTime != null) R.string.screen_time else R.string.app_time),
            format.duration(summary.timeOnPhone),
            spoken = format.spokenDuration(summary.timeOnPhone),
        )
        DayStrip(detail.bounds, detail.segments, hasLegend = false)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            summary.unlocks?.let { InlineStat(UiR.drawable.ic_unlock, colors.phone, stringResource(R.string.unlocks), it.toString()) }
            summary.lastActivity?.let {
                InlineStat(UiR.drawable.ic_clock, colors.system, stringResource(R.string.last_activity), format.time(it))
            }
        }
    }
}
