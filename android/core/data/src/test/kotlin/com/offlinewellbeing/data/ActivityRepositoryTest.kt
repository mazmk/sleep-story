package com.offlinewellbeing.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.offlinewellbeing.engine.ActivityEvent
import com.offlinewellbeing.engine.EventType
import com.offlinewellbeing.engine.HOUR_MS
import com.offlinewellbeing.engine.InsufficientReason
import com.offlinewellbeing.engine.Interval
import com.offlinewellbeing.engine.MINUTE_MS
import com.offlinewellbeing.engine.SleepResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
// The oldest version Robolectric can simulate; the emulator tests in CI cover Android 6.
@Config(sdk = [24, 28, 36])
class ActivityRepositoryTest {
    private val zone = ZoneId.of("Europe/London")
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, ActivityDatabase::class.java).build()
    private var now = at("2026-12-22T09:00")

    private class FakeSource(var access: Boolean = true, var events: List<ActivityEvent>? = emptyList()) : EventSource {
        override fun hasAccess() = access
        override fun read(from: Long, to: Long) = events?.filter { it.timestamp in from until to }
    }

    private val source = FakeSource(events = twoNights())
    private val repository =
        ActivityRepository(context, database, source, InstalledApps(context), clock = { now }, zone = { zone })

    @After
    fun close() = database.close()

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun use(start: String, minutes: Int, app: String): List<ActivityEvent> {
        val t = at(start)
        val end = t + minutes * MINUTE_MS
        return listOf(
            ActivityEvent(t, EventType.SCREEN_ON),
            ActivityEvent(t + 1000, EventType.UNLOCKED),
            ActivityEvent(t + 2000, EventType.APP_FOREGROUND, app),
            ActivityEvent(end - 1000, EventType.APP_BACKGROUND, app),
            ActivityEvent(end, EventType.SCREEN_OFF),
        )
    }

    private fun twoNights() = use("2026-12-20T20:00", 60, "video") + use("2026-12-20T23:20", 20, "video") +
        use("2026-12-21T07:00", 30, "chat") + use("2026-12-21T12:00", 30, "chat") + use("2026-12-21T18:00", 45, "video") +
        use("2026-12-21T23:18", 30, "video") + use("2026-12-22T07:15", 30, "chat")

    private suspend fun night(date: String) = repository.nights.first().first { it.date == LocalDate.parse(date) }

    @Test
    fun estimatesNightsFromCollectedEvents() = runTest {
        assertTrue(repository.sync())
        assertEquals(Interval(at("2026-12-21T23:48"), at("2026-12-22T07:15")), night("2026-12-22").times)
        assertEquals(Interval(at("2026-12-20T23:40"), at("2026-12-21T07:00")), night("2026-12-21").times)
        // Monitoring began at 20:00 that evening, so the night before is unknown.
        assertEquals(SleepResult.Insufficient(InsufficientReason.PARTIAL_COVERAGE).javaClass, night("2026-12-20").result?.javaClass)
    }

    @Test
    fun repeatedSyncsDoNotDuplicate() = runTest {
        repository.sync()
        val first = repository.day(LocalDate.parse("2026-12-21")).summary
        now += 10 * MINUTE_MS
        repository.sync()
        assertEquals(first, repository.day(LocalDate.parse("2026-12-21")).summary)
        assertEquals(4, first.unlocks)
        assertEquals(135 * MINUTE_MS, first.screenTime)
        assertEquals("video", first.apps.first().packageName)
    }

    @Test
    fun aLongPauseLeavesAGapInsteadOfInactivity() = runTest {
        repository.sync()
        now = at("2027-01-10T12:00")
        source.events = use("2027-01-09T10:00", 30, "chat")
        repository.sync()
        assertEquals(2, database.dao().coverage().size)
        assertFalse(repository.day(LocalDate.parse("2027-01-01")).isMonitored)
        assertEquals(SleepResult.Insufficient(InsufficientReason.NO_COVERAGE), night("2027-01-01").result)
    }

    @Test
    fun correctionsWinAndCanBeRemoved() = runTest {
        repository.sync()
        val times = Interval(at("2026-12-22T00:30"), at("2026-12-22T06:30"))
        repository.correct(LocalDate.parse("2026-12-22"), times)
        assertEquals(times, night("2026-12-22").times)
        assertEquals(6 * HOUR_MS, night("2026-12-22").duration)
        repository.removeCorrection(LocalDate.parse("2026-12-22"))
        assertNull(night("2026-12-22").correction)
    }

    @Test
    fun estimatesSurviveStorageUnchanged() = runTest {
        repository.sync()
        val estimate = night("2026-12-22").estimate!!
        assertEquals(estimate, estimate.toRow(LocalDate.parse("2026-12-22"), zone, true).let { mergeNights(listOf(it), emptyList()) }.single().result)
        assertTrue(estimate.factors.isNotEmpty())
    }

    @Test
    fun withoutAccessNothingIsRecorded() = runTest {
        source.access = false
        assertFalse(repository.sync())
        assertTrue(repository.nights.first().isEmpty())
    }

    @Test
    fun aLockedDeviceIsNotMistakenForAnUnusedOne() = runTest {
        source.events = null
        assertFalse(repository.sync())
        assertTrue(database.dao().coverage().isEmpty())
    }

    @Test
    fun exportContainsEverythingAndDeleteRemovesIt() = runTest {
        repository.sync()
        val json = ByteArrayOutputStream().also { repository.export(it) }.toString()
        assertTrue("\"video\"" in json && "SCREEN_OFF" in json && "2026-12-22" in json)
        repository.deleteEverything()
        assertTrue(repository.nights.first().isEmpty())
        assertTrue(database.dao().eventPage(10, 0).isEmpty())
        assertTrue(database.dao().coverage().isEmpty())
    }
}
