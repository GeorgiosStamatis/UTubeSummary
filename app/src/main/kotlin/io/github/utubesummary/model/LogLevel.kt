package io.github.utubesummary.model

/** How much the log files record. A chosen level records its own entries and every more serious one. */
enum class LogLevel {
    ERROR,
    WARNING,
    INFO,
    DEBUG;

    /** True if a log set to this level records an entry of [entry]. */
    fun records(entry: LogLevel): Boolean = entry.ordinal <= ordinal

    companion object {
        /** The level saved as [name]; [fallback] for an unknown or empty one. */
        fun fromName(name: String, fallback: LogLevel = WARNING): LogLevel =
            entries.firstOrNull { it.name == name } ?: fallback
    }
}

/** The limits of the log files and the values the Logs screen offers. */
const val MIN_LOG_KEEP_DAYS = 1
const val MAX_LOG_KEEP_DAYS = 30
const val MIN_LOG_KEEP_MB = 1
const val MAX_LOG_KEEP_MB = 100
val LOG_KEEP_DAYS_OPTIONS = listOf(1, 3, 7, 14, 30)
val LOG_KEEP_MB_OPTIONS = listOf(1, 5, 10, 25, 50, 100)
