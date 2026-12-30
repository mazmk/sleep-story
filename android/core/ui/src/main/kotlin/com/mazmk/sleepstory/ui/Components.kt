package com.mazmk.sleepstory.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One scrolling column, kept to a readable width on tablets and foldables. */
@Composable
fun ScreenList(padding: PaddingValues, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(padding), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/** The surface that everything except sleep itself sits on. */
@Composable
fun Panel(modifier: Modifier = Modifier, spacing: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

/** An icon on a soft disc of its own colour. Always next to text that says the same. */
@Composable
fun IconBadge(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Surface(modifier.size(size), CircleShape, color.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(size / 2), tint = color)
        }
    }
}

/** With very large text, things that normally sit side by side go below each other. */
@Composable
fun isTextLarge(): Boolean = LocalDensity.current.fontScale > 1.3f

data class Stat(@param:DrawableRes val icon: Int, val color: Color, val label: String, val value: String, val spoken: String = value)

/** Numbers with an icon, two to a row and equally tall. */
@Composable
fun StatTiles(stats: List<Stat>, modifier: Modifier = Modifier) {
    val columns = if (isTextLarge()) 1 else 2
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { stat ->
                    Surface(
                        Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = "${stat.label}: ${stat.spoken}" },
                        MaterialTheme.shapes.large,
                        MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconBadge(stat.icon, stat.color, size = 36.dp)
                            Column {
                                Text(stat.value, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    stat.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The main number of a panel, read as one element by screen readers. */
@Composable
fun BigNumber(label: String, value: String, modifier: Modifier = Modifier, spoken: String = value) {
    Column(modifier.clearAndSetSemantics { contentDescription = "$label: $spoken" }) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.displaySmall)
    }
}

/** How much of the largest value this one is. The number itself is always written next to it. */
@Composable
fun ShareBar(share: Float, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().height(6.dp), CircleShape, color.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.CenterStart) {
            Surface(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).fillMaxHeight(), CircleShape, color) {}
        }
    }
}

/** Something the user should know, or can do, before a screen has anything to show. */
@Composable
fun Notice(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_why,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Panel(modifier) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, size = 48.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) Button(onClick = onAction) { Text(action) }
    }
}

/** The same on the night sky, for the first thing a new user sees. */
@Composable
fun NightNotice(title: String, message: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    NightCard(modifier) {
        Icon(painterResource(R.drawable.ic_night), contentDescription = null, Modifier.size(56.dp), tint = NightColors.moon)
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(message, style = MaterialTheme.typography.bodyLarge, color = NightColors.muted)
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = NightColors.top),
        ) { Text(action) }
    }
}

/** Nothing to show here, which is not an error. */
@Composable
fun EmptyState(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.onSurfaceVariant, size = 56.dp)
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Small print below a section. */
@Composable
fun Footnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Loading(label: String) {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = label })
    }
}

/** A smaller number inside a panel, read as one element by screen readers. */
@Composable
fun InlineStat(
    @DrawableRes icon: Int,
    color: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    spoken: String = value,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "$label: $spoken" },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, color, size = 36.dp)
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.bodySmall, color = labelColor)
        }
    }
}
