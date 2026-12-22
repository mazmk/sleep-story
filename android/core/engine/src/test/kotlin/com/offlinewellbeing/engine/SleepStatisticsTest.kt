package com.offlinewellbeing.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SleepStatisticsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun night(daysAgo: Int, bed: Int, wake: Int = 420) =
        SleepNight(today.minusDays(daysAgo.toLong()), ClockTime.normalise(bed), wake, 7 * HOUR_MS)

    @Test
    fun `average bedtime works across midnight`() {
        val s = SleepStatistics.of(listOf(night(0, -10), night(1, 10), night(2, 0)))!!
        assertEquals(0, s.averageBedMinute)
        assertEquals(7, s.bedVariation)
        assertEquals(Regularity.REGULAR, s.regularity)
        assertEquals(100, s.consistency)
    }

    @Test
    fun `an irregular schedule is reported as one`() {
        val s = SleepStatistics.of(listOf(night(0, -180, 300), night(1, 180, 700), night(2, 0, 420), night(3, 240, 800)))!!
        assertEquals(Regularity.IRREGULAR, s.regularity)
    }

    @Test
    fun `consistency needs three nights`() {
        assertNull(SleepStatistics.of(listOf(night(0, 0), night(1, 0)))!!.consistency)
        assertNull(SleepStatistics.of(emptyList()))
    }

    @Test
    fun `medoid ignores one unusual night`() {
        assertEquals(1430, ClockTime.medoid(listOf(1430 to 1, 1425 to 1, 10 to 1, 700 to 1)))
    }

    @Test
    fun `shift is signed across midnight`() {
        val earlier = (7..13).map { night(it, -30) }
        val recent = (0..6).map { night(it, 15) }
        assertEquals(45, SleepStatistics.bedtimeShift(earlier, recent))
        assertTrue(Insight.BedtimeShift(45) in Insights.forSleep(recent + earlier))
    }

    @Test
    fun `use after the usual bedtime is measured up to falling asleep`() {
        val used = listOf(Interval(0, 20 * MINUTE_MS), Interval(30 * MINUTE_MS, 50 * MINUTE_MS))
        assertEquals(
            Insight.UseAfterUsualBedtime(30 * MINUTE_MS),
            Insights.useAfterBedtime(used, usualBedtime = 10 * MINUTE_MS, bedtime = 50 * MINUTE_MS),
        )
        assertNull(Insights.useAfterBedtime(used, usualBedtime = 60 * MINUTE_MS, bedtime = 50 * MINUTE_MS))
    }
}
