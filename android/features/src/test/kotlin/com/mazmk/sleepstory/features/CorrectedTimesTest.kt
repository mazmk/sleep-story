package com.mazmk.sleepstory.features

import com.mazmk.sleepstory.engine.HOUR_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class CorrectedTimesTest {
    private val zone = ZoneId.of("Europe/London")
    private val date = LocalDate.of(2026, 12, 22)

    private fun times(bed: Int, wake: Int, on: LocalDate = date) = correctedTimes(on, bed, wake, zone)

    @Test
    fun `an evening bedtime belongs to the day before`() {
        val times = times(23 * 60 + 30, 7 * 60)!!
        assertEquals(LocalDateTime.of(2026, 12, 21, 23, 30).atZone(zone).toInstant().toEpochMilli(), times.start)
        assertEquals(7 * HOUR_MS + HOUR_MS / 2, times.duration)
    }

    @Test
    fun `a bedtime after midnight belongs to the same day`() = assertEquals(6 * HOUR_MS, times(60, 7 * 60)!!.duration)

    @Test
    fun `clock changes are respected`() =
        assertEquals(7 * HOUR_MS, times(23 * 60, 7 * 60, LocalDate.of(2026, 3, 29))!!.duration)

    @Test
    fun `impossible nights are rejected`() {
        assertNull(times(7 * 60, 7 * 60))
        assertNull(times(8 * 60, 7 * 60))
    }
}
