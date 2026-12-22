package com.offlinewellbeing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One scrolling column, kept to a readable width on tablets and foldables. */
@Composable
fun ScreenList(padding: PaddingValues, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(padding), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

/** Reserved for the one thing on a screen that matters most: sleep. */
@Composable
fun ProminentCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
    val shape = MaterialTheme.shapes.extraLarge
    if (onClick == null) {
        Surface(modifier.fillMaxWidth(), shape, colors.primaryContainer, colors.onPrimaryContainer, content = body)
    } else {
        Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, content = body)
    }
}

/** A number and what it means, read as one element by screen readers. */
@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, spoken: String = value) {
    Column(modifier.widthIn(min = 128.dp).clearAndSetSemantics { contentDescription = "$label: $spoken" }) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Metrics side by side, wrapping when the text is large or the screen narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetricRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
fun Notice(title: String, message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) Button(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun Loading(label: String) {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = label })
    }
}

data class Bar(val label: String, val value: Long, val description: String)

/** Bars that a screen reader can walk through one by one. */
@Composable
fun BarChart(bars: List<Bar>, modifier: Modifier = Modifier) {
    val highest = bars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: return
    val labelEvery = (bars.size + 6) / 7
    Row(modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(if (bars.size > 14) 2.dp else 6.dp)) {
        bars.forEachIndexed { index, bar ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = bar.description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    if (bar.value > 0) {
                        Surface(
                            Modifier.fillMaxWidth().fillMaxHeight(bar.value.toFloat() / highest),
                            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                        ) {}
                    }
                }
                Text(
                    if (index % labelEvery == 0) bar.label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }
}
