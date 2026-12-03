package io.github.utubesummary.util

import android.util.Log
import io.github.utubesummary.BuildConfig

/** An exception of a release build with its message already redacted; the stack frames are those of the original. */
class LoggedException(type: String, message: String, cause: Throwable?) : Exception("$type: $message", cause)

/**
 * The app's log. Debug builds (and the CI debug APK) write everything to Logcat. Release builds hide links, file
 * names and keys with [redactForLog], also in the message of an exception; its stack frames are kept, because they
 * help to find a bug and hold no data.
 */
object AppLog {
    /** Switched off only by tests. */
    @Volatile
    var redact: Boolean = !BuildConfig.DEBUG

    fun d(tag: String, message: String, throwable: Throwable? = null) = write(Log.DEBUG, tag, message, throwable)
    fun i(tag: String, message: String, throwable: Throwable? = null) = write(Log.INFO, tag, message, throwable)
    fun w(tag: String, message: String, throwable: Throwable? = null) = write(Log.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = write(Log.ERROR, tag, message, throwable)

    private fun write(priority: Int, tag: String, message: String, throwable: Throwable?) {
        val text = if (redact) redactForLog(message) else message
        val error = throwable?.let { if (redact) it.redacted() else it }
        Log.println(priority, tag, if (error == null) text else text + "\n" + Log.getStackTraceString(error))
    }

    private fun Throwable.redacted(): Throwable =
        LoggedException(javaClass.name, redactForLog(message.orEmpty()), cause?.redacted()).also {
            it.stackTrace = stackTrace
        }
}
