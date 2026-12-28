package com.mazmk.sleepstory.features

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mazmk.sleepstory.ui.IconBadge
import com.mazmk.sleepstory.ui.Loading
import com.mazmk.sleepstory.ui.NightNotice
import com.mazmk.sleepstory.ui.Notice
import com.mazmk.sleepstory.ui.ShareBar
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.mazmk.sleepstory.ui.R as UiR

@Composable
internal fun <T> LoadContent(load: Load<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) = when (load) {
    Load.Loading -> Loading(stringResource(R.string.loading))
    Load.Failed -> Notice(
        stringResource(R.string.failed_title),
        stringResource(R.string.failed_message),
        action = stringResource(R.string.retry),
        onAction = onRetry,
    )

    is Load.Ready -> content(load.value)
}

/** Explains the access at the moment it is useful, before leaving for system settings. */
@Composable
internal fun AccessNotice() {
    val context = LocalContext.current
    NightNotice(
        stringResource(R.string.access_title),
        stringResource(R.string.access_message),
        action = stringResource(R.string.access_action),
        onAction = { openUsageAccess(context) },
    )
}

private fun openUsageAccess(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // A few devices have no such screen and list the setting under general settings.
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Composable
internal fun AppIcon(model: WellbeingViewModel, packageName: String, size: Dp = 40.dp) {
    val icon by produceState<ImageBitmap?>(null, packageName) { value = model.icon(packageName)?.asImageBitmap() }
    val image = icon
    if (image != null) {
        Image(image, contentDescription = null, Modifier.size(size))
    } else {
        IconBadge(UiR.drawable.ic_apps, MaterialTheme.dataColors.phone, size = size)
    }
}

@Composable
internal fun ButtonContent(@DrawableRes icon: Int, text: String) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
    Text(text, Modifier.padding(start = 8.dp))
}

/** Holds rows that bring their own padding, so that a pressed row lights up nearly from edge to edge. */
@Composable
internal fun ListPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(8.dp), content = content)
    }
}

/** A row with a title, a detail and a trailing value; the building block of every list. */
@Composable
internal fun ValueRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge)
                    if (detail != null) {
                        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
            }
            below?.invoke()
        }
    }
}

/** An app with its share of the time spent in the most used one. */
@Composable
internal fun AppRow(model: WellbeingViewModel, app: String, label: String, total: Long, highest: Long, detail: String? = null, onClick: (() -> Unit)? = null) {
    ValueRow(
        title = label,
        value = rememberFormat().duration(total),
        detail = detail,
        onClick = onClick,
        leading = { AppIcon(model, app) },
        below = { ShareBar(total.toFloat() / highest.coerceAtLeast(1), MaterialTheme.dataColors.phone) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateBar(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    val format = rememberFormat()
    var isPicking by remember { mutableStateOf(false) }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(date.minusDays(1)) }) {
                Icon(painterResource(UiR.drawable.ic_previous), stringResource(R.string.previous_day))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                TextButton(onClick = { isPicking = true }) {
                    Text(
                        if (date == today) stringResource(R.string.today) else format.day(date),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            IconButton(onClick = { onChange(date.plusDays(1)) }, enabled = date < today) {
                Icon(painterResource(UiR.drawable.ic_next), stringResource(R.string.next_day))
            }
        }
    }
    if (isPicking) {
        // The Material date picker works in UTC midnights whatever the local time zone.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toUtcDate() <= today
            },
        )
        DatePickerDialog(
            onDismissRequest = { isPicking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(it.toUtcDate()) }
                    isPicking = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { isPicking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
