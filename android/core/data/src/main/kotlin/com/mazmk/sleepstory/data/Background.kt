package com.mazmk.sleepstory.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mazmk.sleepstory.engine.ActivityEvent
import com.mazmk.sleepstory.engine.EventType
import com.mazmk.sleepstory.engine.MINUTE_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Saves events before the OS forgets them. Android keeps several days, so it does not matter when
 * this runs, or that some manufacturers delay it.
 */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        ActivityRepository.get(applicationContext).sync()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/**
 * Phones correct their clock by a fraction of a second all the time, and each correction is
 * broadcast. Only a real jump makes timestamps untrustworthy.
 */
private fun clockJumped(context: Context, now: Long): Boolean {
    val preferences = context.getSharedPreferences("clock", Context.MODE_PRIVATE)
    val bootedAt = now - SystemClock.elapsedRealtime()
    val before = preferences.getLong("bootedAt", bootedAt)
    preferences.edit { putLong("bootedAt", bootedAt) }
    return abs(bootedAt - before) >= 2 * MINUTE_MS
}

/** Notes system changes that usage events do not include. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        // A restart moves the reference point without the clock having jumped.
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            context.getSharedPreferences("clock", Context.MODE_PRIVATE)
                .edit { putLong("bootedAt", now - SystemClock.elapsedRealtime()) }
        }
        val event = when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED -> ActivityEvent(now, EventType.CLOCK_CHANGED)
            Intent.ACTION_TIME_CHANGED -> ActivityEvent(now, EventType.CLOCK_CHANGED).takeIf { clockJumped(context, now) }
            // From Android 10 the usage events contain an exact startup event.
            Intent.ACTION_BOOT_COMPLETED -> ActivityEvent(now - SystemClock.elapsedRealtime(), EventType.STARTUP)
                .takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q }

            else -> null
        } ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ActivityRepository.get(context).recordSystemEvent(event)
            } finally {
                pending.finish()
            }
        }
    }
}
