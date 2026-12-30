package com.mazmk.sleepstory.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.ConfigurationCompat
import com.mazmk.sleepstory.engine.HOUR_MS
import com.mazmk.sleepstory.engine.MINUTE_MS
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formats values the way the user's language and 12/24-hour setting ask for. */
class Format(private val context: Context, val locale: Locale) {
    private val timePattern = pattern(if (DateFormat.is24HourFormat(context)) "Hm" else "hma")
    private val hourPattern = pattern(if (DateFormat.is24HourFormat(context)) "H" else "ha")
    private val dayPattern = pattern("EEEEdMMMM")
    private val shortDayPattern = pattern("dMMM")
    private val monthPattern = pattern("LLLLyyyy")

    private fun pattern(skeleton: String) =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

    fun time(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).format(timePattern)

    fun time(minuteOfDay: Int): String = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(timePattern)

    /** For an axis, where minutes would only take up space. */
    fun hour(hour: Int): String = LocalTime.of(hour, 0).format(hourPattern)

    fun day(date: LocalDate): String = date.format(dayPattern)

    fun shortDay(date: LocalDate): String = date.format(shortDayPattern)

    fun month(month: YearMonth): String = month.format(monthPattern)

    fun duration(ms: Long): String {
        val minutes = (ms / MINUTE_MS).toInt()
        return when {
            ms in 1 until MINUTE_MS -> context.getString(R.string.duration_under_minute)
            minutes < 60 -> context.getString(R.string.duration_minutes, minutes)
            minutes % 60 == 0 -> context.getString(R.string.duration_hours, minutes / 60)
            else -> context.getString(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
        }
    }

    /** Decimal hours, for places too small for hours and minutes. */
    fun hours(ms: Long): String = String.format(locale, "%.1f", ms.toDouble() / HOUR_MS)

    /** Written out for screen readers. */
    fun spokenDuration(ms: Long): String {
        val minutes = (ms / MINUTE_MS).toInt()
        val resources = context.resources
        val hoursText = resources.getQuantityString(R.plurals.spoken_hours, minutes / 60, minutes / 60)
        val minutesText = resources.getQuantityString(R.plurals.spoken_minutes, minutes % 60, minutes % 60)
        return when {
            minutes < 60 -> minutesText
            minutes % 60 == 0 -> hoursText
            else -> "$hoursText $minutesText"
        }
    }
}

@Composable
fun rememberFormat(): Format {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { Format(context, ConfigurationCompat.getLocales(configuration)[0] ?: Locale.ROOT) }
}
