package com.mazmk.sleepstory.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** The unique index makes reading the same events from the OS twice harmless. */
@Entity(tableName = "events", indices = [Index("timestamp", "type", "packageName", unique = true)])
data class EventRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val type: Int,
    /** Empty when not about an app. Not null, because SQLite never treats two nulls as duplicates. */
    val packageName: String,
)

/** A time range for which events were collected without a gap. */
@Entity(tableName = "coverage")
data class CoverageRow(@PrimaryKey val start: Long, val end: Long)

/** Kept so that history stays readable after an app is uninstalled. */
@Entity(tableName = "apps")
data class AppRow(@PrimaryKey val packageName: String, val label: String)

/** An estimate, kept after the events behind it have been pruned. */
@Entity(tableName = "nights")
data class NightRow(
    @PrimaryKey val date: String,
    val zone: String,
    /** Null when there is no estimate; [reason] then says why. */
    val bedtime: Long?,
    val wakeTime: Long?,
    val sleepDuration: Long?,
    val longestStart: Long?,
    val longestEnd: Long?,
    val score: Int?,
    val confidence: String?,
    val reason: String?,
    val factors: String,
    val interruptions: String,
    /** True once no future event can change the result. */
    val settled: Boolean,
)

@Entity(tableName = "corrections")
data class CorrectionRow(@PrimaryKey val date: String, val zone: String, val bedtime: Long, val wakeTime: Long)

@Dao
interface ActivityDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvents(events: List<EventRow>)

    @Query("SELECT * FROM events WHERE timestamp >= :from AND timestamp < :to ORDER BY timestamp, id")
    suspend fun events(from: Long, to: Long): List<EventRow>

    @Query("SELECT * FROM events ORDER BY timestamp, id LIMIT :limit OFFSET :offset")
    suspend fun eventPage(limit: Int, offset: Int): List<EventRow>

    @Query("DELETE FROM events WHERE timestamp < :before")
    suspend fun pruneEvents(before: Long)

    @Query("SELECT * FROM coverage ORDER BY start")
    suspend fun coverage(): List<CoverageRow>

    @Query("DELETE FROM coverage")
    suspend fun clearCoverage()

    @Insert
    suspend fun insertCoverage(rows: List<CoverageRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveApps(apps: List<AppRow>)

    @Query("SELECT * FROM apps")
    suspend fun apps(): List<AppRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveNight(night: NightRow)

    @Query("SELECT * FROM nights ORDER BY date DESC")
    fun observeNights(): Flow<List<NightRow>>

    @Query("SELECT * FROM nights ORDER BY date DESC")
    suspend fun nights(): List<NightRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCorrection(correction: CorrectionRow)

    @Query("DELETE FROM corrections WHERE date = :date")
    suspend fun deleteCorrection(date: String)

    @Query("SELECT * FROM corrections ORDER BY date DESC")
    fun observeCorrections(): Flow<List<CorrectionRow>>

    @Query("SELECT * FROM corrections ORDER BY date DESC")
    suspend fun corrections(): List<CorrectionRow>

    @Transaction
    suspend fun record(events: List<EventRow>, coverage: List<CoverageRow>) {
        insertEvents(events)
        clearCoverage()
        insertCoverage(coverage)
    }
}

@Database(
    entities = [EventRow::class, CoverageRow::class, AppRow::class, NightRow::class, CorrectionRow::class],
    version = 1,
)
abstract class ActivityDatabase : RoomDatabase() {
    abstract fun dao(): ActivityDao
}
