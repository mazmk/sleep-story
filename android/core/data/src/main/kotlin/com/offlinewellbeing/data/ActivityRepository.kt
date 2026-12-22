package com.offlinewellbeing.data

import android.content.Context
import android.graphics.Bitmap
import android.os.BatteryManager
import androidx.room.Room
import androidx.room.withTransaction
import com.offlinewellbeing.engine.ActivityAnalyzer
import com.offlinewellbeing.engine.ActivityEvent
import com.offlinewellbeing.engine.Confidence
import com.offlinewellbeing.engine.DailySummary
import com.offlinewellbeing.engine.DeviceActivity
import com.offlinewellbeing.engine.EventType
import com.offlinewellbeing.engine.HOUR_MS
import com.offlinewellbeing.engine.HistoryNight
import com.offlinewellbeing.engine.Interval
import com.offlinewellbeing.engine.SignalSource
import com.offlinewellbeing.engine.SleepEstimator
import com.offlinewellbeing.engine.SleepInput
import com.offlinewellbeing.engine.Timeline
import com.offlinewellbeing.engine.TimelineSegment
import com.offlinewellbeing.engine.merged
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class DayDetail(
    val date: LocalDate,
    val bounds: Interval,
    val summary: DailySummary,
    val segments: List<TimelineSegment>,
    val events: List<ActivityEvent>,
    val sleep: List<Interval>,
    /** False when nothing was monitored that day, so empty does not mean unused. */
    val isMonitored: Boolean,
)

class ActivityRepository internal constructor(
    private val context: Context,
    private val database: ActivityDatabase,
    private val source: EventSource,
    private val apps: InstalledApps,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val dao = database.dao()
    private val syncLock = Mutex()

    fun hasAccess(): Boolean = source.hasAccess()

    fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone()).toLocalDate()

    /** Known nights, newest first. */
    val nights: Flow<List<Night>> = combine(dao.observeNights(), dao.observeCorrections(), ::mergeNights).flowOn(io)

    /** Copies new events from the OS, which forgets them after a few days, and updates estimates. */
    suspend fun sync(): Boolean = withContext(io) {
        syncLock.withLock {
            if (!source.hasAccess()) return@withLock false
            val now = clock()
            val coverage = dao.coverage().map { Interval(it.start, it.end) }
            val lastEnd = coverage.lastOrNull()?.end?.takeIf { it <= now }
            // The overlap catches events the OS wrote late.
            val isRecent = lastEnd != null && now - lastEnd < SAFE_RETENTION
            val from = if (isRecent) lastEnd!! - HOUR_MS else now - MAX_RETENTION
            val events = source.read(from, now) ?: return@withLock false

            val start = if (isRecent) lastEnd else events.firstOrNull()?.timestamp
            if (start != null) {
                val covered = (coverage + Interval(start, now)).merged().map { CoverageRow(it.start, it.end) }
                val charging = listOfNotNull(EventType.CHARGING_OBSERVED.takeIf { isCharging() }).map { ActivityEvent(now, it) }
                dao.record((events + charging).map(::toRow), covered)
            }
            rememberLabels(events)
            dao.pruneEvents(now - KEEP_EVENTS)
            updateNights(now)
            true
        }
    }

    internal suspend fun recordSystemEvent(event: ActivityEvent) = withContext(io) {
        dao.insertEvents(listOf(toRow(event)))
    }

    suspend fun day(date: LocalDate): DayDetail = withContext(io) {
        val now = clock()
        val bounds = dayBounds(date)
        val activity = analyze(bounds, now)
        val coverage = dao.coverage().map { Interval(it.start, it.end) }
        val sleep = mergeNights(dao.nights(), dao.corrections()).mapNotNull { it.times }.filter { it.overlaps(bounds) }
        DayDetail(
            date = date,
            bounds = bounds,
            summary = DailySummary.of(activity, bounds, apps.notApps()),
            segments = Timeline.segments(activity, bounds, coverage, sleep, now),
            events = activity.events.filter { bounds.contains(it.timestamp) },
            sleep = sleep,
            isMonitored = coverage.any { it.overlaps(bounds) },
        )
    }

    /** Raw events and derived use in a range, such as one night. */
    suspend fun activity(range: Interval): DeviceActivity = withContext(io) {
        val activity = analyze(range, clock())
        activity.copy(events = activity.events.filter { range.contains(it.timestamp) })
    }

    /** One summary per monitored day, oldest first. */
    suspend fun summaries(from: LocalDate, to: LocalDate): Map<LocalDate, DailySummary> = withContext(io) {
        val range = Interval(dayBounds(from).start, dayBounds(to).end)
        val activity = analyze(range, clock())
        val coverage = dao.coverage().map { Interval(it.start, it.end) }
        val hidden = apps.notApps()
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }
            .map { it to dayBounds(it) }
            .filter { (_, bounds) -> coverage.any { it.overlaps(bounds) } }
            .associate { (date, bounds) -> date to DailySummary.of(activity, bounds, hidden) }
    }

    suspend fun labels(): Map<String, String> = withContext(io) { dao.apps().associate { it.packageName to it.label } }

    suspend fun icon(packageName: String): Bitmap? = withContext(io) { apps.icon(packageName) }

    suspend fun correct(date: LocalDate, times: Interval) = withContext(io) {
        dao.saveCorrection(CorrectionRow(date.toString(), zone().id, times.start, times.end))
    }

    suspend fun removeCorrection(date: LocalDate) = withContext(io) { dao.deleteCorrection(date.toString()) }

    suspend fun export(output: OutputStream) = withContext(io) { Exporter(dao).write(output) }

    /** Waits for a running sync, so it cannot write rows back afterwards. */
    suspend fun deleteEverything() = withContext(io) {
        syncLock.withLock {
            database.clearAllTables()
            // Without this the deleted rows stay readable in the file until they are overwritten.
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            database.openHelper.writableDatabase.execSQL("VACUUM")
        }
    }

    private suspend fun analyze(range: Interval, now: Long): DeviceActivity {
        // Starts a day early, so a session that crosses into the range is seen from its beginning.
        val rows = dao.events(range.start - 24 * HOUR_MS, range.end)
        return ActivityAnalyzer.analyze(rows.mapNotNull(::toEvent), minOf(now, range.end))
    }

    private suspend fun updateNights(now: Long) = database.withTransaction {
        val zone = zone()
        val coverage = dao.coverage().map { Interval(it.start, it.end) }
        val firstStart = coverage.firstOrNull()?.start ?: return@withTransaction
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val oldest = maxOf(Instant.ofEpochMilli(firstStart).atZone(zone).toLocalDate(), today.minusDays(MAX_BACKFILL_DAYS))
        val settled = dao.nights().filter { it.settled }.map { it.date }.toSet()

        // Oldest first, because each night learns from the ones before it.
        for (date in generateSequence(oldest) { it.plusDays(1) }.takeWhile { it <= today }) {
            if (date.toString() in settled) continue
            val range = SleepEstimator.requiredRange(date, zone)
            val activity = analyze(range, now)
            val times = activity.events.groupBy({ it.type }, { it.timestamp })
            val result = SleepEstimator.estimate(
                SleepInput(
                    night = date,
                    zone = zone,
                    now = now,
                    source = SignalSource.PHONE_USE,
                    hasScreenEvents = activity.hasScreenEvents,
                    coverage = coverage,
                    usage = activity.usagePeriods(),
                    deviceOff = activity.deviceOff,
                    clockChanges = times[EventType.CLOCK_CHANGED].orEmpty(),
                    chargingSamples = times[EventType.CHARGING_OBSERVED].orEmpty(),
                    history = historyBefore(date),
                ),
            )
            dao.saveNight(result.toRow(date, zone, settled = now >= range.end))
        }
    }

    private suspend fun historyBefore(date: LocalDate): List<HistoryNight> =
        mergeNights(dao.nights(), dao.corrections())
            .filter { it.date < date && (it.correction != null || it.estimate?.confidence.isReliable()) }
            .take(HISTORY_NIGHTS)
            .mapNotNull { night ->
                night.toSleepNight()?.let { HistoryNight(it.bedMinute, it.wakeMinute, if (night.correction != null) 2 else 1) }
            }

    private fun Confidence?.isReliable() = this == Confidence.HIGH || this == Confidence.MEDIUM

    private suspend fun rememberLabels(events: List<ActivityEvent>) {
        val found = events.mapNotNullTo(HashSet()) { it.packageName }
        dao.saveApps(found.mapNotNull { name -> apps.label(name)?.let { AppRow(name, it) } })
    }

    private fun isCharging(): Boolean =
        (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).isCharging

    private fun dayBounds(date: LocalDate): Interval = Interval(
        date.atStartOfDay(zone()).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(zone()).toInstant().toEpochMilli(),
    )

    private fun toRow(e: ActivityEvent) = EventRow(timestamp = e.timestamp, type = e.type.code, packageName = e.packageName.orEmpty())

    private fun toEvent(row: EventRow): ActivityEvent? =
        EventType.fromCode(row.type)?.let { ActivityEvent(row.timestamp, it, row.packageName.ifEmpty { null }) }

    companion object {
        private const val DAY = 24 * HOUR_MS

        /** Android promises only "a few days". Within this span nothing should have been dropped. */
        private const val SAFE_RETENTION = 3 * DAY
        private const val MAX_RETENTION = 14 * DAY
        private const val KEEP_EVENTS = 90 * DAY
        private const val MAX_BACKFILL_DAYS = 90L
        private const val HISTORY_NIGHTS = 28

        @Volatile
        private var instance: ActivityRepository? = null

        /** One per process: the sync lock and the database must be shared with background work. */
        fun get(context: Context): ActivityRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val database = Room.databaseBuilder(app, ActivityDatabase::class.java, "activity.db").build()
                ActivityRepository(app, database, UsageEventSource(app), InstalledApps(app)).also { instance = it }
            }
        }
    }
}
