package com.mazmk.sleepstory.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mazmk.sleepstory.ui.Bar
import com.mazmk.sleepstory.ui.BarChart
import com.mazmk.sleepstory.ui.BigNumber
import com.mazmk.sleepstory.ui.EmptyState
import com.mazmk.sleepstory.ui.Footnote
import com.mazmk.sleepstory.ui.Format
import com.mazmk.sleepstory.ui.InlineStat
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import com.mazmk.sleepstory.ui.R as UiR

@Composable
fun AppsScreen(model: WellbeingViewModel, padding: PaddingValues, onApp: (String, LocalDate) -> Unit) {
    val format = rememberFormat()
    val today = model.today
    var dateText by rememberSaveable { mutableStateOf(today.toString()) }
    val date = LocalDate.parse(dateText)
    val hasAccess by model.hasAccess.collectAsStateWithLifecycle()
    val labels by model.labels.collectAsStateWithLifecycle()
    val day by remember(date) { model.day(date) }.collectAsStateWithLifecycle(Load.Loading)

    ScreenList(padding) {
        item { DateBar(date, today) { dateText = it.toString() } }
        if (!hasAccess) item { AccessNotice() }
        item {
            LoadContent(day, model::refresh) { detail ->
                val s = detail.summary
                when {
                    !detail.isMonitored -> Panel { EmptyState(UiR.drawable.ic_apps, stringResource(R.string.not_monitored)) }
                    s.apps.isEmpty() -> Panel { EmptyState(UiR.drawable.ic_apps, stringResource(R.string.nothing_recorded)) }
                    else -> Panel {
                        val colors = MaterialTheme.dataColors
                        BigNumber(stringResource(R.string.app_time), format.duration(s.appTime), spoken = format.spokenDuration(s.appTime))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InlineStat(UiR.drawable.ic_apps, colors.phone, stringResource(R.string.sessions), s.sessionCount.toString())
                            s.longestSession?.let {
                                InlineStat(
                                    UiR.drawable.ic_longest,
                                    colors.system,
                                    stringResource(R.string.longest_session, labels[it.packageName] ?: it.packageName),
                                    format.duration(it.interval.duration),
                                    spoken = format.spokenDuration(it.interval.duration),
                                )
                            }
                        }
                    }
                }
            }
        }
        (day as? Load.Ready)?.value?.summary?.apps?.takeIf { it.isNotEmpty() }?.let { apps ->
            item {
                ListPanel {
                    apps.forEach { app ->
                        AppRow(
                            model,
                            app.packageName,
                            labels[app.packageName] ?: app.packageName,
                            app.total,
                            apps.first().total,
                            detail = pluralStringResource(R.plurals.session_count, app.sessions.size, app.sessions.size),
                        ) { onApp(app.packageName, date) }
                    }
                }
            }
        }
    }
}

@Composable
fun AppDetailScreen(model: WellbeingViewModel, packageName: String, start: LocalDate, padding: PaddingValues) {
    val format = rememberFormat()
    var dateText by rememberSaveable { mutableStateOf(start.toString()) }
    val date = LocalDate.parse(dateText)
    val day by remember(date) { model.day(date) }.collectAsStateWithLifecycle(Load.Loading)
    val week by remember { model.summaries(7) }.collectAsStateWithLifecycle(Load.Loading)
    val usage = (day as? Load.Ready)?.value?.summary?.apps?.firstOrNull { it.packageName == packageName }

    ScreenList(padding) {
        item { DateBar(date, model.today) { dateText = it.toString() } }
        item {
            LoadContent(day, model::refresh) {
                Panel {
                    if (usage == null) {
                        EmptyState(UiR.drawable.ic_apps, stringResource(R.string.app_not_used))
                    } else {
                        val colors = MaterialTheme.dataColors
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(model, packageName, size = 56.dp)
                            BigNumber(stringResource(R.string.total), format.duration(usage.total), spoken = format.spokenDuration(usage.total))
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InlineStat(
                                UiR.drawable.ic_wake, colors.wake, stringResource(R.string.first_used),
                                format.time(usage.sessions.first().interval.start),
                            )
                            InlineStat(
                                UiR.drawable.ic_clock, colors.system, stringResource(R.string.last_used),
                                format.time(usage.sessions.last().interval.end),
                            )
                        }
                    }
                }
            }
        }
        item { SectionTitle(stringResource(R.string.last_7_days)) }
        item {
            LoadContent(week, model::refresh) { days ->
                Panel {
                    BarChart(
                        days.map { (d, summary) ->
                            dayBar(d, summary.apps.firstOrNull { it.packageName == packageName }?.total ?: 0, format)
                        },
                        MaterialTheme.dataColors.phone,
                        initiallySelected = days.keys.indexOf(date).takeIf { it >= 0 } ?: days.size - 1,
                    )
                }
            }
        }
        if (usage != null) {
            item { SectionTitle(stringResource(R.string.sessions)) }
            item {
                ListPanel {
                    usage.sessions.forEach { session ->
                        ValueRow(
                            title = stringResource(
                                R.string.time_range,
                                format.time(session.interval.start),
                                format.time(session.interval.end),
                            ),
                            value = format.duration(session.interval.duration),
                            detail = stringResource(session.end.text),
                        )
                    }
                }
            }
            item { Footnote(stringResource(R.string.sessions_note)) }
        }
    }
}

/** Time on the phone, or in one app, on one day. */
internal fun dayBar(date: LocalDate, total: Long, format: Format) = Bar(
    label = date.dayOfMonth.toString(),
    value = total,
    title = format.day(date),
    text = format.duration(total),
    description = "${format.day(date)}: ${format.spokenDuration(total)}",
)
