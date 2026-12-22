package com.offlinewellbeing.features

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.offlinewellbeing.ui.MetricRow
import com.offlinewellbeing.ui.ScreenList
import com.offlinewellbeing.ui.SectionTitle

@Composable
fun SettingsScreen(model: WellbeingViewModel, versionName: String, padding: PaddingValues) {
    var confirmsDeletion by remember { mutableStateOf(false) }
    var exportResult by remember { mutableStateOf<Int?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) model.export(uri) { exportResult = if (it) R.string.export_done else R.string.export_failed }
    }
    ScreenList(padding) {
        item { SectionTitle(stringResource(R.string.privacy)) }
        item { Fact(R.string.privacy_what, R.string.privacy_what_text) }
        item { Fact(R.string.privacy_why, R.string.privacy_why_text) }
        item { Fact(R.string.privacy_where, R.string.privacy_where_text) }
        item { Fact(R.string.privacy_how, R.string.privacy_how_text) }
        item { Fact(R.string.privacy_delete, R.string.privacy_delete_text) }

        item { SectionTitle(stringResource(R.string.your_data)) }
        item {
            MetricRow {
                FilledTonalButton(onClick = { saver.launch("offline-wellbeing.json") }) { Text(stringResource(R.string.export)) }
                OutlinedButton(onClick = { confirmsDeletion = true }) { Text(stringResource(R.string.delete_all)) }
            }
        }
        item { Text(stringResource(exportResult ?: R.string.export_note), style = MaterialTheme.typography.bodySmall) }

        item { SectionTitle(stringResource(R.string.this_device)) }
        item {
            Text(
                stringResource(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) R.string.device_full else R.string.device_no_screen_events,
                ),
            )
        }
        item { Text(stringResource(R.string.version, versionName), style = MaterialTheme.typography.bodySmall) }
    }
    if (confirmsDeletion) {
        AlertDialog(
            onDismissRequest = { confirmsDeletion = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteEverything()
                    confirmsDeletion = false
                }) { Text(stringResource(R.string.delete_all)) }
            },
            dismissButton = { TextButton(onClick = { confirmsDeletion = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Fact(title: Int, text: Int) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
