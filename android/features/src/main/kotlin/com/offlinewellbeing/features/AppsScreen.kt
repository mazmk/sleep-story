package com.offlinewellbeing.features

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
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
import com.offlinewellbeing.ui.Bar
import com.offlinewellbeing.ui.BarChart
import com.offlinewellbeing.ui.Metric
import com.offlinewellbeing.ui.MetricRow
import com.offlinewellbeing.ui.ScreenList
import com.offlinewellbeing.ui.SectionTitle
import com.offlinewellbeing.ui.rememberFormat
import java.time.LocalDate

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
                    !detail.isMonitored -> Text(stringResource(R.string.not_monitored))
                    s.apps.isEmpty() -> Text(stringResource(R.string.nothing_recorded))
                    else -> MetricRow {
                        Metric(stringResource(R.string.app_time), format.duration(s.appTime), spoken = format.spokenDuration(s.appTime))
                        Metric(stringResource(R.string.sessions), s.sessionCount.toString())
                        s.longestSession?.let {
                            Metric(
                                stringResource(R.string.longest_session, labels[it.packageName] ?: it.packageName),
                                format.duration(it.interval.duration),
                                spoken = format.spokenDuration(it.interval.duration),
                            )
                        }
                    }
                }
            }
        }
        (day as? Load.Ready)?.value?.summary?.apps?.forEach { app ->
            item(app.packageName) {
                ValueRow(
                    title = labels[app.packageName] ?: app.packageName,
                    value = format.duration(app.total),
                    detail = pluralStringResource(R.plurals.session_count, app.sessions.size, app.sessions.size),
                    modifier = Modifier.clickable { onApp(app.packageName, date) },
                    leading = { AppIcon(model, app.packageName) },
                )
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
                if (usage == null) {
                    Text(stringResource(R.string.app_not_used))
                } else {
                    MetricRow {
                        Metric(stringResource(R.string.total), format.duration(usage.total), spoken = format.spokenDuration(usage.total))
                        Metric(stringResource(R.string.first_used), format.time(usage.sessions.first().interval.start))
                        Metric(stringResource(R.string.last_used), format.time(usage.sessions.last().interval.end))
                    }
                }
            }
        }
        if (usage != null) {
            item { SectionTitle(stringResource(R.string.sessions)) }
            usage.sessions.forEach { session ->
                item {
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
            item {
                Text(
                    stringResource(R.string.sessions_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { SectionTitle(stringResource(R.string.last_7_days)) }
        item {
            LoadContent(week, model::refresh) { days ->
                BarChart(
                    days.map { (d, summary) ->
                        val total = summary.apps.firstOrNull { it.packageName == packageName }?.total ?: 0
                        Bar(d.dayOfMonth.toString(), total, "${format.day(d)}: ${format.spokenDuration(total)}")
                    },
                )
            }
        }
    }
}
