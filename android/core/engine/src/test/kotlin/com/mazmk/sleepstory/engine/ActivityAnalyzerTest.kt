package com.mazmk.sleepstory.engine

import com.mazmk.sleepstory.engine.EventType.APP_BACKGROUND
import com.mazmk.sleepstory.engine.EventType.APP_FOREGROUND
import com.mazmk.sleepstory.engine.EventType.CHARGING_OBSERVED
import com.mazmk.sleepstory.engine.EventType.LOCKED
import com.mazmk.sleepstory.engine.EventType.SCREEN_OFF
import com.mazmk.sleepstory.engine.EventType.SCREEN_ON
import com.mazmk.sleepstory.engine.EventType.SHUTDOWN
import com.mazmk.sleepstory.engine.EventType.STARTUP
import com.mazmk.sleepstory.engine.EventType.UNLOCKED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityAnalyzerTest {
    private fun m(minutes: Number) = (minutes.toDouble() * MINUTE_MS).toLong()
    private fun event(minute: Number, type: EventType, app: String? = null) = ActivityEvent(m(minute), type, app)
    private fun analyze(vararg events: ActivityEvent, now: Number = 1000) = ActivityAnalyzer.analyze(events.toList(), m(now))

    @Test
    fun `a reported background transition ends a session`() {
        val a = analyze(event(1, APP_FOREGROUND, "a"), event(5, APP_BACKGROUND, "a"))
        assertEquals(listOf(AppSession("a", Interval(m(1), m(5)), EndEvidence.REPORTED)), a.sessions)
    }

    @Test
    fun `moving between screens of one app is one session`() {
        val a = analyze(
            event(1, APP_FOREGROUND, "a"), event(2, APP_BACKGROUND, "a"),
            event(2.01, APP_FOREGROUND, "a"), event(4, APP_BACKGROUND, "a"),
            event(9, APP_FOREGROUND, "a"), event(10, APP_BACKGROUND, "a"),
        )
        assertEquals(listOf(Interval(m(1), m(4)), Interval(m(9), m(10))), a.sessions.map { it.interval })
    }

    @Test
    fun `screen off ends a session that was never backgrounded, as an inference`() {
        val a = analyze(event(0, SCREEN_ON), event(1, APP_FOREGROUND, "a"), event(3, SCREEN_OFF))
        assertEquals(EndEvidence.INFERRED_FROM_SCREEN_OFF, a.sessions.single().end)
        assertTrue(a.screenPeriods.single().unlocked)
    }

    @Test
    fun `a missing screen off does not turn the night into screen time`() {
        val a = analyze(event(0, SCREEN_ON), event(1, UNLOCKED), event(480, SCREEN_ON), event(485, SCREEN_OFF))
        assertEquals(listOf(Interval(m(0), m(1)), Interval(m(480), m(485))), a.screenPeriods.map { it.interval })
    }

    @Test
    fun `charging samples taken by the app do not extend a lost period`() {
        val a = analyze(event(0, SCREEN_ON), event(1, UNLOCKED), event(200, CHARGING_OBSERVED), event(480, SCREEN_ON))
        assertEquals(Interval(m(0), m(1)), a.screenPeriods.first().interval)
    }

    @Test
    fun `shutdown closes everything and records the time off`() {
        val a = analyze(event(0, SCREEN_ON), event(1, APP_FOREGROUND, "a"), event(5, SHUTDOWN), event(60, STARTUP))
        assertEquals(EndEvidence.INFERRED_FROM_SHUTDOWN, a.sessions.single().end)
        assertEquals(listOf(Interval(m(5), m(60))), a.deviceOff)
    }

    @Test
    fun `open sessions are ongoing`() {
        val a = analyze(event(1, APP_FOREGROUND, "a"), now = 10)
        assertEquals(AppSession("a", Interval(m(1), m(10)), EndEvidence.ONGOING), a.sessions.single())
    }

    @Test
    fun `a brief locked screen is weak evidence and an unlocked one is strong`() {
        val a = analyze(event(0, SCREEN_ON), event(0.5, SCREEN_OFF), event(9, SCREEN_ON), event(9.1, UNLOCKED), event(9.5, SCREEN_OFF))
        assertEquals(listOf(false, true), a.usagePeriods().map { it.strong })
    }

    @Test
    fun `summary counts, clips to the day and hides the launcher`() {
        val a = analyze(
            event(-10, SCREEN_ON), event(-9, UNLOCKED), event(-5, APP_FOREGROUND, "a"), event(5, APP_BACKGROUND, "a"),
            event(5, APP_FOREGROUND, "home"), event(6, SCREEN_OFF), event(6, LOCKED),
            event(20, SCREEN_ON), event(21, UNLOCKED), event(21, APP_FOREGROUND, "b"), event(24, SCREEN_OFF),
        )
        val day = DailySummary.of(a, Interval(0, m(1440)), hidden = setOf("home"))
        assertEquals(m(10), day.screenTime)
        assertEquals(m(8), day.appTime)
        assertEquals(1, day.unlocks)
        assertEquals(listOf("a", "b"), day.apps.map { it.packageName })
        assertEquals(0L, day.firstActivity)
        assertEquals(m(24), day.lastActivity)
        assertEquals("a", day.longestSession?.packageName)
    }

    @Test
    fun `information the OS does not report is null rather than zero`() {
        val day = DailySummary.of(analyze(event(1, APP_FOREGROUND, "a"), event(2, APP_BACKGROUND, "a")), Interval(0, m(1440)))
        assertNull(day.screenTime)
        assertNull(day.unlocks)
        assertNull(day.screenOns)
        assertEquals(m(1), day.timeOnPhone)
    }

    @Test
    fun `timeline has no gaps and separates every state`() {
        val a = analyze(
            event(100, SCREEN_ON), event(101, APP_FOREGROUND, "a"), event(110, APP_BACKGROUND, "a"), event(111, SCREEN_OFF),
            event(120, SCREEN_ON), event(121, SCREEN_OFF), event(500, SCREEN_ON), event(501, SCREEN_OFF),
        )
        val segments = Timeline.segments(
            a, Interval(0, m(1440)), listOf(Interval(m(50), m(600))), listOf(Interval(m(200), m(500))), m(600),
        )
        assertEquals(
            listOf("UNKNOWN", "INACTIVE", "SCREEN_ON", "APP_USE", "SCREEN_ON", "SCREEN_OFF", "SCREEN_ON", "INACTIVE", "SLEEP", "SCREEN_ON", "INACTIVE"),
            segments.map { it.state.name },
        )
        for ((x, y) in segments.zipWithNext()) assertEquals(x.interval.end, y.interval.start)
        assertEquals(m(600), segments.last().interval.end)
    }
}
