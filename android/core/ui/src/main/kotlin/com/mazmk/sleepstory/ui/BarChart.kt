package com.mazmk.sleepstory.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** @property label below the bar. [title] and [text] name the day and its value once the bar is selected. */
data class Bar(val label: String, val value: Long, val title: String, val text: String, val description: String)

/** One bar per day. Tapping one shows its value; a screen reader can walk through them one by one. */
@Composable
fun BarChart(bars: List<Bar>, color: Color, modifier: Modifier = Modifier, initiallySelected: Int = bars.lastIndex) {
    val highest = bars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: return
    var selected by remember(bars, initiallySelected) { mutableIntStateOf(initiallySelected) }
    val labelEvery = (bars.size + 6) / 7
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Each bar has this as its description.
        Column(Modifier.clearAndSetSemantics {}) {
            Text(bars[selected].title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(bars[selected].text, style = MaterialTheme.typography.headlineSmall)
        }
        Row(Modifier.fillMaxWidth().height(168.dp)) {
            bars.forEachIndexed { index, bar ->
                val isSelected = index == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clearAndSetSemantics { contentDescription = bar.description }
                        .selectable(isSelected, remember { MutableInteractionSource() }, indication = null) { selected = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.weight(1f).widthIn(max = 28.dp).fillMaxWidth().padding(horizontal = if (bars.size > 14) 1.dp else 3.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        // A day without a value keeps a visible foot, so the days stay countable.
                        val share = (bar.value.toFloat() / highest).coerceAtLeast(0.03f)
                        Surface(
                            Modifier.fillMaxWidth().fillMaxHeight(share),
                            shape = RoundedCornerShape(8.dp),
                            color = if (bar.value == 0L) MaterialTheme.colorScheme.surfaceVariant else if (isSelected) color else color.copy(alpha = 0.35f),
                        ) {}
                    }
                    Text(
                        if ((bars.lastIndex - index) % labelEvery == 0) bar.label else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }
    }
}
