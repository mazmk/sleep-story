package com.mazmk.sleepstory.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colours on the night sky, which is dark in the light theme too. */
object NightColors {
    val content = Color.White
    val muted = Color(0xFFCBD2F5)
    val moon = Color(0xFFC3CCFF)
    val dawn = Color(0xFFFFC08F)
    internal val top = Color(0xFF111A4A)
    internal val middle = Color(0xFF28337F)
    internal val bottom = Color(0xFF454A9E)
}

// Fixed positions, as fractions of the card, so the sky does not change between visits.
// Mostly to the right and along the edges, away from text.
private val stars = listOf(
    0.03f to 0.2f, 0.04f to 0.56f, 0.02f to 0.8f, 0.45f to 0.05f, 0.62f to 0.07f, 0.74f to 0.12f,
    0.86f to 0.07f, 0.95f to 0.22f, 0.97f to 0.4f, 0.95f to 0.58f, 0.97f to 0.74f,
)

/** The night sky, reserved for the one thing on a screen that matters most: sleep. */
@Composable
fun NightCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().drawBehind { drawSky() }.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
    val shape = MaterialTheme.shapes.extraLarge
    if (onClick == null) {
        Surface(modifier.fillMaxWidth(), shape, NightColors.top, NightColors.content, content = body)
    } else {
        Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = NightColors.top, contentColor = NightColors.content, content = body)
    }
}

private fun DrawScope.drawSky() {
    drawRect(Brush.verticalGradient(listOf(NightColors.top, NightColors.middle, NightColors.bottom)))
    drawRect(
        Brush.radialGradient(
            listOf(NightColors.dawn.copy(alpha = 0.32f), Color.Transparent),
            center = Offset(size.width, size.height * 1.1f),
            radius = size.width * 0.75f,
        ),
    )
    stars.forEachIndexed { index, (x, y) ->
        drawCircle(
            Color.White.copy(alpha = if (index % 3 == 0) 0.75f else 0.4f),
            radius = (if (index % 4 == 0) 1.6.dp else 1.dp).toPx(),
            center = Offset(size.width * x, size.height * y),
        )
    }
}

/** A period on the dial, in minutes after midnight. It may run past midnight. */
data class DialSpan(val startMinute: Int, val minutes: Int)

/**
 * A 24-hour clock with midnight at the top and noon at the bottom, on which the sleep is an arc.
 * It says nothing that the text beside it does not, so it has no description of its own.
 */
@Composable
fun SleepDial(sleep: DialSpan, awake: List<DialSpan>, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val moon = painterResource(R.drawable.ic_sleep)
    val sun = painterResource(R.drawable.ic_wake)
    // Drawn in once, and not again each time the card scrolls back into view.
    var wasShown by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (wasShown) 1f else 0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
        wasShown = true
    }
    Box(modifier.widthIn(max = 264.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 26.dp.toPx()
            val radius = (size.minDimension - stroke) / 2
            drawCircle(Color.White.copy(alpha = 0.1f), radius, style = Stroke(stroke))
            for (hour in 0 until 24) {
                val isMain = hour % 6 == 0
                drawLine(
                    Color.White.copy(alpha = if (isMain) 0.7f else 0.25f),
                    onDial(hour * 60f, radius - stroke / 2 - 6.dp.toPx()),
                    onDial(hour * 60f, radius - stroke / 2 - (if (isMain) 13.dp else 9.dp).toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val shown = sleep.minutes * progress.value
            drawSleep(sleep.startMinute, shown, radius, stroke)
            awake.forEach { gap ->
                val offset = Math.floorMod(gap.startMinute - sleep.startMinute, DAY_MINUTES)
                if (offset + gap.minutes <= shown) {
                    // At least wide enough to see, however short the interruption.
                    val sweep = (gap.minutes * DEGREES_PER_MINUTE).coerceAtLeast(2f)
                    drawDialArc(NightColors.middle, gap.startMinute * DEGREES_PER_MINUTE, sweep, radius, stroke * 0.5f, StrokeCap.Butt)
                }
            }
            drawIcon(moon, onDial(sleep.startMinute.toFloat(), radius))
            if (progress.value > 0.9f) drawIcon(sun, onDial((sleep.startMinute + sleep.minutes).toFloat(), radius))
        }
        content()
    }
}

private const val DAY_MINUTES = 24 * 60
private const val DEGREES_PER_MINUTE = 360f / DAY_MINUTES

private fun DrawScope.onDial(minute: Float, radius: Float): Offset {
    val angle = (minute * DEGREES_PER_MINUTE - 90) * PI / 180
    return center + Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
}

/** Short pieces, each a little closer to dawn: a sweep gradient would have a seam at some hour. */
private fun DrawScope.drawSleep(startMinute: Int, minutes: Float, radius: Float, stroke: Float) {
    val pieces = 48
    val sweep = minutes * DEGREES_PER_MINUTE / pieces
    if (sweep <= 0f) return
    for (i in 0 until pieces) {
        val isEnd = i == 0 || i == pieces - 1
        drawDialArc(
            lerp(NightColors.moon, NightColors.dawn, i / (pieces - 1f)),
            startMinute * DEGREES_PER_MINUTE + i * sweep,
            // Overlapping slightly hides the joins.
            if (isEnd) sweep else sweep + 0.5f,
            radius,
            stroke,
            if (isEnd) StrokeCap.Round else StrokeCap.Butt,
        )
    }
}

private fun DrawScope.drawDialArc(color: Color, start: Float, sweep: Float, radius: Float, stroke: Float, cap: StrokeCap) {
    drawArc(
        color,
        startAngle = start - 90,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = center - Offset(radius, radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(stroke, cap = cap),
    )
}

private fun DrawScope.drawIcon(icon: Painter, at: Offset) {
    val side = 16.dp.toPx()
    translate(at.x - side / 2, at.y - side / 2) {
        with(icon) { draw(Size(side, side), colorFilter = ColorFilter.tint(NightColors.top)) }
    }
}
