package io.github.utubesummary.data.provider

import io.github.utubesummary.domain.logging.formatLogBlock
import io.github.utubesummary.domain.logging.formatLogLine
import io.github.utubesummary.domain.logging.logFileDate
import io.github.utubesummary.domain.logging.logFileName
import io.github.utubesummary.domain.logging.logFilesToDelete
import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.LogFolder
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.LogLevel
import io.github.utubesummary.util.AppLog
import io.github.utubesummary.util.LogSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LogFiles"
private const val FLUSH_DELAY_MILLIS = 1_000L
private const val QUEUE_CAPACITY = 2_000
private const val WRITES_BETWEEN_CLEANUPS = 200
private const val BYTES_PER_MB = 1_000_000L
private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

private data class LogSettings(
    val enabled: Boolean = false,
    val level: LogLevel = LogLevel.WARNING,
    val folderUri: String = "",
    val keepDays: Int = 7,
    val keepMb: Int = 10,
)

/**
 * Writes the log files (Settings → Data → Logs): one file `app-YYYY-MM-DD.log` per day in the folder the user chose,
 * for the chosen level. Lines are collected and written once a second, so a burst of lines costs one write. Files older
 * than the chosen number of days are deleted, and the oldest ones when the files together exceed the chosen size.
 * A folder that cannot be written sets [problem]; the lines are then dropped and writing is tried again with the next
 * ones. It is both the sink of [AppLog] and the log of the requests to the model, which appear only at Debug.
 */
@Singleton
class FolderLogWriter @Inject constructor(
    preferences: UserPreferencesRepository,
    private val folder: SafLogFolder,
) : LogSink, LlmDebugLog, LogFolder {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<String>(QUEUE_CAPACITY, BufferOverflow.DROP_OLDEST)
    private val _problem = MutableStateFlow(false)
    override val problem: StateFlow<Boolean> = _problem.asStateFlow()

    @Volatile
    private var settings = LogSettings()

    /** Logging is on, a folder is chosen and the app still has access to it. */
    @Volatile
    private var active = false

    private var lastCleanupDay: LocalDate? = null
    private var writesSinceCleanup = 0

    init {
        scope.launch {
            preferences.preferencesFlow
                .map {
                    LogSettings(it.logEnabled, LogLevel.fromName(it.logLevel), it.logFolderUri, it.logKeepDays, it.logKeepMb)
                }
                .distinctUntilChanged()
                .collect { next ->
                    settings = next
                    active = next.enabled && next.folderUri.isNotBlank() && folder.hasAccess(next.folderUri)
                    _problem.value = false
                    lastCleanupDay = null
                }
        }
        scope.launch { flushLoop() }
    }

    override fun accepts(level: LogLevel): Boolean = active && settings.level.records(level)

    override fun write(level: LogLevel, tag: String, message: String) {
        queue.trySend(formatLogLine(now(), level, tag, message))
    }

    override val isEnabled: Boolean get() = accepts(LogLevel.DEBUG)

    override fun append(title: String, text: String) {
        if (!isEnabled) return
        queue.trySend(formatLogBlock(now(), LogLevel.DEBUG, "LlmRequest", title, text))
    }

    override fun grantAccess(folderUri: String) = folder.grantAccess(folderUri)

    override fun hasAccess(folderUri: String): Boolean = folder.hasAccess(folderUri)

    override fun folderName(folderUri: String): String? = folder.folderName(folderUri)

    override suspend fun deleteAll() = withContext(Dispatchers.IO) {
        folder.listWithSizes().filter { logFileDate(it.name) != null }.forEach { folder.delete(it.name) }
    }

    private fun now(): String = LocalDateTime.now().format(timeFormat)

    /** Collects what arrives for a moment, then writes it in one go. */
    private suspend fun flushLoop() {
        while (true) {
            val first = queue.receive()
            delay(FLUSH_DELAY_MILLIS)
            val text = StringBuilder(first)
            while (true) {
                val next = queue.tryReceive().getOrNull() ?: break
                text.append(next)
            }
            writeToFolder(text.toString())
        }
    }

    private suspend fun writeToFolder(text: String) {
        if (!active) return
        try {
            folder.append(logFileName(LocalDate.now()), text)
            _problem.value = false
            cleanupIfDue()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            onWriteFailed(e)
        } catch (e: RuntimeException) {
            onWriteFailed(e)
        }
    }

    private fun onWriteFailed(e: Exception) {
        // Only the first failure is logged: logging it again each time would only fill the queue.
        if (!_problem.value) {
            _problem.value = true
            AppLog.w(TAG, "The log folder cannot be written: ${e.message}")
        }
    }

    /** Once a day, and every few hundred writes, deletes the files that are too old or too many. */
    private suspend fun cleanupIfDue() {
        val today = LocalDate.now()
        writesSinceCleanup++
        if (lastCleanupDay == today && writesSinceCleanup < WRITES_BETWEEN_CLEANUPS) return
        lastCleanupDay = today
        writesSinceCleanup = 0
        val limits = settings
        val doomed = logFilesToDelete(
            files = folder.listWithSizes(),
            today = today,
            keepDays = limits.keepDays,
            keepBytes = limits.keepMb * BYTES_PER_MB,
        )
        doomed.forEach { folder.delete(it) }
    }
}
