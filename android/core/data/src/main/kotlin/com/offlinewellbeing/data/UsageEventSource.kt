package com.offlinewellbeing.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.offlinewellbeing.engine.ActivityEvent
import com.offlinewellbeing.engine.EventType

/** Where raw events come from; replaced in tests. */
interface EventSource {
    fun hasAccess(): Boolean

    /** Events the OS still remembers, or null when it cannot answer right now. */
    fun read(from: Long, to: Long): List<ActivityEvent>?
}

class UsageEventSource(private val context: Context) : EventSource {
    private val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    override fun hasAccess(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(op, Process.myUid(), context.packageName)
        }
        if (mode != AppOpsManager.MODE_DEFAULT) return mode == AppOpsManager.MODE_ALLOWED
        // "Default" defers to the ordinary permission, which some manufacturers grant that way.
        return context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    override fun read(from: Long, to: Long): List<ActivityEvent>? {
        // Null until the first unlock after a restart, from Android 11.
        val events: UsageEvents = try {
            manager.queryEvents(from, to)
        } catch (_: SecurityException) {
            // Access was withdrawn between the check and the query.
            null
        } ?: return null
        val out = ArrayList<ActivityEvent>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = typeOf(event.eventType) ?: continue
            val isApp = type == EventType.APP_FOREGROUND || type == EventType.APP_BACKGROUND
            out += ActivityEvent(event.timeStamp, type, if (isApp) event.packageName ?: continue else null)
        }
        return out
    }

    /**
     * Older versions simply never deliver the newer types. ACTIVITY_RESUMED and ACTIVITY_PAUSED have
     * the same values as the MOVE_TO_ constants they replaced in Android 10.
     */
    @Suppress("InlinedApi")
    private fun typeOf(code: Int): EventType? = when (code) {
        UsageEvents.Event.ACTIVITY_RESUMED -> EventType.APP_FOREGROUND
        UsageEvents.Event.ACTIVITY_PAUSED -> EventType.APP_BACKGROUND
        UsageEvents.Event.SCREEN_INTERACTIVE -> EventType.SCREEN_ON
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> EventType.SCREEN_OFF
        UsageEvents.Event.KEYGUARD_SHOWN -> EventType.LOCKED
        UsageEvents.Event.KEYGUARD_HIDDEN -> EventType.UNLOCKED
        UsageEvents.Event.DEVICE_SHUTDOWN -> EventType.SHUTDOWN
        UsageEvents.Event.DEVICE_STARTUP -> EventType.STARTUP
        else -> null
    }
}
