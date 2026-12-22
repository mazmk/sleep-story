package com.offlinewellbeing.engine

/** How we know when a period ended. Only [REPORTED] is a fact; the others are deductions. */
enum class EndEvidence {
    /** The OS reported the move to the background. This does not mean the app was closed. */
    REPORTED,
    INFERRED_FROM_SCREEN_OFF,
    INFERRED_FROM_SHUTDOWN,
    INFERRED_FROM_NEXT_EVENT,
    ONGOING,
}

data class AppSession(val packageName: String, val interval: Interval, val end: EndEvidence)

data class ScreenPeriod(val interval: Interval, val unlocked: Boolean, val end: EndEvidence)

/** Everything derived from the raw events of some time range. */
data class DeviceActivity(
    val events: List<ActivityEvent>,
    val sessions: List<AppSession>,
    /** Empty when the OS reports no screen events; see [hasScreenEvents]. */
    val screenPeriods: List<ScreenPeriod>,
    val deviceOff: List<Interval>,
) {
    val hasScreenEvents: Boolean = events.any { it.type == EventType.SCREEN_ON || it.type == EventType.SCREEN_OFF }
    val hasUnlockEvents: Boolean = events.any { it.type == EventType.UNLOCKED || it.type == EventType.LOCKED }

    /** Phone use as the sleep estimator needs it. */
    fun usagePeriods(): List<UsagePeriod> {
        val apps = sessions.map { it.interval }.merged()
        if (!hasScreenEvents) return apps.map { UsagePeriod(it, strong = true) }
        val screen = screenPeriods.map { period ->
            val deliberate = period.unlocked || period.interval.duration > GLANCE_MS
            UsagePeriod(period.interval, deliberate)
        }
        return screen + apps.map { UsagePeriod(it, strong = true) }
    }

    private companion object {
        const val GLANCE_MS = 2 * MINUTE_MS
    }
}

object ActivityAnalyzer {
    /** Moving between two screens of one app briefly backgrounds it; that is not a new session. */
    private const val SAME_SESSION_GAP = 2_000L

    fun analyze(rawEvents: List<ActivityEvent>, now: Long): DeviceActivity {
        // Stable sort: events with equal timestamps keep the order in which the OS reported them.
        val events = rawEvents.filter { it.timestamp <= now }.sortedBy { it.timestamp }
        val foreground = LinkedHashMap<String, Long>()
        val sessions = ArrayList<AppSession>()
        val screens = ArrayList<ScreenPeriod>()
        val off = ArrayList<Interval>()
        var screenOnAt: Long? = null
        var unlocked = false
        var shutdownAt: Long? = null
        var previous = Long.MIN_VALUE

        fun closeApps(at: Long, evidence: EndEvidence) {
            foreground.forEach { (app, start) -> sessions += AppSession(app, Interval(start, maxOf(start, at)), evidence) }
            foreground.clear()
        }

        fun closeScreen(at: Long, evidence: EndEvidence) {
            screenOnAt?.let { screens += ScreenPeriod(Interval(it, maxOf(it, at)), unlocked, evidence) }
            screenOnAt = null
            unlocked = false
        }

        for (event in events) {
            val t = event.timestamp
            when (event.type) {
                EventType.APP_FOREGROUND -> event.packageName?.let { app ->
                    if (app !in foreground) foreground[app] = t
                    if (screenOnAt != null) unlocked = true
                }

                EventType.APP_BACKGROUND -> event.packageName?.let { app ->
                    foreground.remove(app)?.let { sessions += AppSession(app, Interval(it, t), EndEvidence.REPORTED) }
                }

                EventType.SCREEN_ON -> {
                    // A second "on" means the "off" was lost. The screen went off some time after
                    // the last event we have, so end the period there rather than overstate it.
                    if (screenOnAt != null) {
                        closeApps(previous, EndEvidence.INFERRED_FROM_NEXT_EVENT)
                        closeScreen(previous, EndEvidence.INFERRED_FROM_NEXT_EVENT)
                    }
                    screenOnAt = t
                }

                EventType.SCREEN_OFF -> {
                    closeApps(t, EndEvidence.INFERRED_FROM_SCREEN_OFF)
                    closeScreen(t, EndEvidence.REPORTED)
                }

                EventType.UNLOCKED -> if (screenOnAt != null) unlocked = true

                EventType.SHUTDOWN -> {
                    closeApps(t, EndEvidence.INFERRED_FROM_SHUTDOWN)
                    closeScreen(t, EndEvidence.INFERRED_FROM_SHUTDOWN)
                    shutdownAt = t
                }

                EventType.STARTUP -> {
                    closeApps(previous, EndEvidence.INFERRED_FROM_NEXT_EVENT)
                    closeScreen(previous, EndEvidence.INFERRED_FROM_NEXT_EVENT)
                    shutdownAt?.let { off += Interval(it, t) }
                    shutdownAt = null
                }

                EventType.LOCKED, EventType.CLOCK_CHANGED, EventType.CHARGING_OBSERVED -> Unit
            }
            // Charging samples come from our own background work, not from the user or the OS.
            if (event.type != EventType.CHARGING_OBSERVED) previous = t
        }
        closeApps(now, EndEvidence.ONGOING)
        closeScreen(now, EndEvidence.ONGOING)

        return DeviceActivity(events, joinSessions(sessions), screens, off)
    }

    private fun joinSessions(sessions: List<AppSession>): List<AppSession> {
        val out = ArrayList<AppSession>()
        val lastIndex = HashMap<String, Int>()
        for (next in sessions.sortedBy { it.interval.start }) {
            val i = lastIndex[next.packageName]
            val last = i?.let(out::get)
            if (last != null && next.interval.start - last.interval.end <= SAME_SESSION_GAP) {
                val end = maxOf(last.interval.end, next.interval.end)
                out[i] = last.copy(interval = Interval(last.interval.start, end), end = next.end)
            } else {
                lastIndex[next.packageName] = out.size
                out += next
            }
        }
        return out.filter { it.interval.duration > 0 }
    }
}
