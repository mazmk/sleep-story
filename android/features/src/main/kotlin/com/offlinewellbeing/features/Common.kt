package com.offlinewellbeing.features

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.offlinewellbeing.ui.Loading
import com.offlinewellbeing.ui.Notice
import com.offlinewellbeing.ui.rememberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.offlinewellbeing.ui.R as UiR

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
    Notice(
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
internal fun AppIcon(model: WellbeingViewModel, packageName: String) {
    val icon by produceState<ImageBitmap?>(null, packageName) { value = model.icon(packageName)?.asImageBitmap() }
    val image = icon
    if (image != null) {
        Image(image, contentDescription = null, Modifier.size(40.dp))
    } else {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(UiR.drawable.ic_apps), contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** A row with a title, a detail and a trailing value; the building block of every list. */
@Composable
internal fun ValueRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateBar(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    val format = rememberFormat()
    var isPicking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(date.minusDays(1)) }) {
            Icon(painterResource(UiR.drawable.ic_previous), stringResource(R.string.previous_day))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            TextButton(onClick = { isPicking = true }) {
                Text(if (date == today) stringResource(R.string.today) else format.day(date))
            }
        }
        IconButton(onClick = { onChange(date.plusDays(1)) }, enabled = date < today) {
            Icon(painterResource(UiR.drawable.ic_next), stringResource(R.string.next_day))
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
