package com.mazmk.sleepstory.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    primary = Color(0xFF4250BF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E4FF),
    onPrimaryContainer = Color(0xFF111C6B),
    secondary = Color(0xFF565C7A),
    secondaryContainer = Color(0xFFDDE2FF),
    onSecondaryContainer = Color(0xFF1B2459),
    tertiary = Color(0xFF9A4B12),
    background = Color(0xFFF3F5FC),
    onBackground = Color(0xFF151A30),
    surface = Color(0xFFF3F5FC),
    onSurface = Color(0xFF151A30),
    surfaceVariant = Color(0xFFE2E6F3),
    onSurfaceVariant = Color(0xFF555C78),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEBEEF8),
    surfaceContainerHighest = Color(0xFFE2E6F3),
    outline = Color(0xFF7A819C),
    outlineVariant = Color(0xFFCDD3E6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB4BFFF),
    onPrimary = Color(0xFF16206E),
    primaryContainer = Color(0xFF2B3680),
    onPrimaryContainer = Color(0xFFE0E4FF),
    secondary = Color(0xFFBFC5E0),
    secondaryContainer = Color(0xFF2E3869),
    onSecondaryContainer = Color(0xFFDDE2FF),
    tertiary = Color(0xFFFFB787),
    background = Color(0xFF0A0E1C),
    onBackground = Color(0xFFE8EBFA),
    surface = Color(0xFF0A0E1C),
    onSurface = Color(0xFFE8EBFA),
    surfaceVariant = Color(0xFF293150),
    onSurfaceVariant = Color(0xFFA9B1CE),
    surfaceContainerLowest = Color(0xFF070A15),
    surfaceContainerLow = Color(0xFF12172B),
    surfaceContainer = Color(0xFF151B31),
    surfaceContainerHigh = Color(0xFF1F2742),
    surfaceContainerHighest = Color(0xFF293150),
    outline = Color(0xFF7C85A6),
    outlineVariant = Color(0xFF353E60),
)

/** One colour for each kind of information, the same on every screen. Each is readable as text on a card. */
@Immutable
data class DataColors(val sleep: Color, val wake: Color, val phone: Color, val system: Color)

private val LightData = DataColors(
    sleep = Color(0xFF4250BF),
    wake = Color(0xFF9A4B12),
    phone = Color(0xFF0B7480),
    system = Color(0xFFA03A6B),
)

private val DarkData = DataColors(
    sleep = Color(0xFFB4BFFF),
    wake = Color(0xFFFFB787),
    phone = Color(0xFF62D2DC),
    system = Color(0xFFF7A9CB),
)

private val LocalDataColors = staticCompositionLocalOf { LightData }

val MaterialTheme.dataColors: DataColors
    @Composable @ReadOnlyComposable get() = LocalDataColors.current

private val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun TextStyle.figtree(weight: FontWeight) = copy(fontFamily = Figtree, fontWeight = weight)

private val Type = Typography().run {
    copy(
        displayLarge = displayLarge.figtree(FontWeight.Bold),
        displayMedium = displayMedium.figtree(FontWeight.Bold),
        displaySmall = displaySmall.figtree(FontWeight.Bold),
        headlineLarge = headlineLarge.figtree(FontWeight.Bold),
        headlineMedium = headlineMedium.figtree(FontWeight.Bold),
        headlineSmall = headlineSmall.figtree(FontWeight.Bold),
        titleLarge = titleLarge.figtree(FontWeight.Bold),
        titleMedium = titleMedium.figtree(FontWeight.SemiBold),
        titleSmall = titleSmall.figtree(FontWeight.SemiBold),
        bodyLarge = bodyLarge.figtree(FontWeight.Normal),
        bodyMedium = bodyMedium.figtree(FontWeight.Normal),
        bodySmall = bodySmall.figtree(FontWeight.Normal),
        labelLarge = labelLarge.figtree(FontWeight.SemiBold),
        labelMedium = labelMedium.figtree(FontWeight.Medium),
        labelSmall = labelSmall.figtree(FontWeight.Medium),
    )
}

private val Rounded = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** The app's own night-sky colours, light or dark as the system is. */
@Composable
fun WellbeingTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalDataColors provides if (dark) DarkData else LightData) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = Rounded, typography = Type, content = content)
    }
}
