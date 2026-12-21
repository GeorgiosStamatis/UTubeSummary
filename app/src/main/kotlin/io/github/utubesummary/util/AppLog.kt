package io.github.utubesummary.util

import android.util.Log
import io.github.utubesummary.BuildConfig
import io.github.utubesummary.model.LogLevel

/** An exception of a release build with its message already redacted; the stack frames are those of the original. */
class LoggedException(type: String, message: String, cause: Throwable?) : Exception("$type: $message", cause)

/** Receives the lines of [AppLog] as well as Logcat: the log files of Settings → Data → Logs. */
interface LogSink {
    /** Whether an entry of [level] is wanted; asked first, so a line nobody wants costs nothing. */
    fun accepts(level: LogLevel): Boolean

    fun write(level: LogLevel, tag: String, message: String)
}

/**
 * The app's log. Debug builds (and the CI debug APK) write everything to Logcat. Release builds hide links, file
 * names and keys with [redactForLog], also in the message of an exception; its stack frames are kept, because they
 * help to find a bug and hold no data. The same text goes to the [sink] (the log files) when the user turned them on.
 */
object AppLog {
    /** Switched off only by tests. */
    @Volatile
    var redact: Boolean = !BuildConfig.DEBUG

    /** The log files; set once by the app at its start. */
    @Volatile
    var sink: LogSink? = null

    fun d(tag: String, message: String, throwable: Throwable? = null) =
        write(Log.DEBUG, LogLevel.DEBUG, tag, message, throwable)

    fun i(tag: String, message: String, throwable: Throwable? = null) =
        write(Log.INFO, LogLevel.INFO, tag, message, throwable)

    fun w(tag: String, message: String, throwable: Throwable? = null) =
        write(Log.WARN, LogLevel.WARNING, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) =
        write(Log.ERROR, LogLevel.ERROR, tag, message, throwable)

    private fun write(priority: Int, level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val text = if (redact) redactForLog(message) else message
        val error = throwable?.let { if (redact) it.redacted() else it }
        val line = if (error == null) text else text + "\n" + Log.getStackTraceString(error)
        Log.println(priority, tag, line)
        val target = sink
        if (target != null && target.accepts(level)) target.write(level, tag, line)
    }

    private fun Throwable.redacted(): Throwable =
        LoggedException(javaClass.name, redactForLog(message.orEmpty()), cause?.redacted()).also {
            it.stackTrace = stackTrace
        }
}
