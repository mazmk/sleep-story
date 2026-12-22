package com.offlinewellbeing.engine

/** An event exactly as the operating system reported it. Nothing here is inferred. */
data class ActivityEvent(val timestamp: Long, val type: EventType, val packageName: String? = null)

/** [code] is stored in the database: never change or reuse one. */
enum class EventType(val code: Int) {
    APP_FOREGROUND(1),
    APP_BACKGROUND(2),
    SCREEN_ON(3),
    SCREEN_OFF(4),
    LOCKED(5),
    UNLOCKED(6),
    SHUTDOWN(7),
    STARTUP(8),
    CLOCK_CHANGED(9),
    CHARGING_OBSERVED(10),
    ;

    companion object {
        private val byCode = entries.associateBy(EventType::code)

        fun fromCode(code: Int): EventType? = byCode[code]
    }
}
