package com.offlinewellbeing.engine

data class AppUsage(val packageName: String, val total: Long, val sessions: List<AppSession>)

/** One day of use. Null means the OS does not report that information, which is not the same as 0. */
data class DailySummary(
    val screenTime: Long?,
    val appTime: Long,
    val unlocks: Int?,
    val screenOns: Int?,
    val screenOffs: Int?,
    val apps: List<AppUsage>,
    val sessionCount: Int,
    val longestSession: AppSession?,
    val firstActivity: Long?,
    val lastActivity: Long?,
) {
    /** The best available measure of time on the phone. */
    val timeOnPhone: Long get() = screenTime ?: appTime

    companion object {
        /**
         * @param hidden packages such as the home screen, which are not apps the user chose to use.
         * They still count towards screen time.
         */
        fun of(activity: DeviceActivity, day: Interval, hidden: Set<String> = emptySet()): DailySummary {
            val sessions = activity.sessions.mapNotNull { session ->
                if (session.packageName in hidden) return@mapNotNull null
                session.interval.clippedTo(day)?.let { session.copy(interval = it) }
            }
            val screens = activity.screenPeriods.mapNotNull { it.interval.clippedTo(day) }
            val events = activity.events.filter { day.contains(it.timestamp) }
            fun count(type: EventType) = events.count { it.type == type }
            val used = (screens + sessions.map { it.interval }).merged()
            return DailySummary(
                screenTime = screens.takeIf { activity.hasScreenEvents }?.sumOf { it.duration },
                // Merged, so two apps side by side do not count the same minute twice.
                appTime = sessions.map { it.interval }.merged().sumOf { it.duration },
                unlocks = if (activity.hasUnlockEvents) count(EventType.UNLOCKED) else null,
                screenOns = if (activity.hasScreenEvents) count(EventType.SCREEN_ON) else null,
                screenOffs = if (activity.hasScreenEvents) count(EventType.SCREEN_OFF) else null,
                apps = sessions.groupBy { it.packageName }
                    .map { (app, s) -> AppUsage(app, s.sumOf { it.interval.duration }, s) }
                    .sortedWith(compareByDescending<AppUsage> { it.total }.thenBy { it.packageName }),
                sessionCount = sessions.size,
                longestSession = sessions.maxByOrNull { it.interval.duration },
                firstActivity = used.firstOrNull()?.start,
                lastActivity = used.lastOrNull()?.end,
            )
        }
    }
}
