package com.mazmk.sleepstory.features

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mazmk.sleepstory.ui.Footnote
import com.mazmk.sleepstory.ui.IconBadge
import com.mazmk.sleepstory.ui.NightCard
import com.mazmk.sleepstory.ui.NightColors
import com.mazmk.sleepstory.ui.Panel
import com.mazmk.sleepstory.ui.ScreenList
import com.mazmk.sleepstory.ui.SectionTitle
import com.mazmk.sleepstory.ui.dataColors
import com.mazmk.sleepstory.ui.R as UiR

@Composable
fun SettingsScreen(model: WellbeingViewModel, versionName: String, padding: PaddingValues) {
    var confirmsDeletion by remember { mutableStateOf(false) }
    var exportResult by remember { mutableStateOf<Int?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) model.export(uri) { exportResult = if (it) R.string.export_done else R.string.export_failed }
    }
    ScreenList(padding) {
        item {
            NightCard {
                Icon(painterResource(UiR.drawable.ic_privacy), contentDescription = null, Modifier.size(40.dp), tint = NightColors.moon)
                Text(stringResource(R.string.privacy_promise), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.privacy_how_text), color = NightColors.muted)
            }
        }
        item { SectionTitle(stringResource(R.string.privacy)) }
        item {
            val colors = MaterialTheme.dataColors
            Panel(spacing = 20.dp) {
                Fact(UiR.drawable.ic_phone, colors.phone, R.string.privacy_what, R.string.privacy_what_text)
                Fact(UiR.drawable.ic_why, colors.sleep, R.string.privacy_why, R.string.privacy_why_text)
                Fact(UiR.drawable.ic_storage, colors.system, R.string.privacy_where, R.string.privacy_where_text)
                Fact(UiR.drawable.ic_delete, colors.wake, R.string.privacy_delete, R.string.privacy_delete_text)
            }
        }

        item { SectionTitle(stringResource(R.string.your_data)) }
        item {
            Panel {
                Button(onClick = { saver.launch("sleep-story.json") }, Modifier.fillMaxWidth()) {
                    ButtonContent(UiR.drawable.ic_export, stringResource(R.string.export))
                }
                OutlinedButton(
                    onClick = { confirmsDeletion = true },
                    Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    ButtonContent(UiR.drawable.ic_delete, stringResource(R.string.delete_all))
                }
                Text(
                    stringResource(exportResult ?: R.string.export_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionTitle(stringResource(R.string.this_device)) }
        item {
            Panel {
                Text(
                    stringResource(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) R.string.device_full else R.string.device_no_screen_events,
                    ),
                )
            }
        }
        item { Footnote(stringResource(R.string.version, versionName)) }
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
private fun Fact(@DrawableRes icon: Int, color: Color, @StringRes title: Int, @StringRes text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconBadge(icon, color)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
