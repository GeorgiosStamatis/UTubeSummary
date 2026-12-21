package io.github.utubesummary.domain.logging

import io.github.utubesummary.model.LogLevel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A log file in the log folder: its name and size in bytes. */
data class LogFileInfo(val name: String, val sizeBytes: Long)

private val dateFormat = DateTimeFormatter.ISO_LOCAL_DATE
private val nameRegex = Regex("""app-(\d{4}-\d{2}-\d{2})\.log""")

/** The file of one day: `app-2026-12-21.log`. */
fun logFileName(date: LocalDate): String = "app-${dateFormat.format(date)}.log"

/** The day a log file name stands for; null for a file that is not a log of the app (it is never touched). */
fun logFileDate(name: String): LocalDate? =
    nameRegex.matchEntire(name)?.let { runCatching { LocalDate.parse(it.groupValues[1], dateFormat) }.getOrNull() }

/**
 * The log files to delete: those older than [keepDays] days (today counts as day one), then the oldest ones until the
 * rest fit in [keepBytes]. Files that do not look like a log of the app are left alone. The newest file is never
 * deleted for size alone, so the file being written to stays.
 */
fun logFilesToDelete(files: List<LogFileInfo>, today: LocalDate, keepDays: Int, keepBytes: Long): List<String> {
    val dated = files.mapNotNull { file -> logFileDate(file.name)?.let { it to file } }.sortedBy { it.first }
    val oldest = today.minusDays((keepDays - 1).coerceAtLeast(0).toLong())
    val tooOld = dated.filter { it.first.isBefore(oldest) }.map { it.second.name }

    val remaining = dated.filterNot { it.second.name in tooOld }.toMutableList()
    val bySize = mutableListOf<String>()
    var total = remaining.sumOf { it.second.sizeBytes }
    while (total > keepBytes && remaining.size > 1) {
        val oldestFile = remaining.removeAt(0).second
        bySize += oldestFile.name
        total -= oldestFile.sizeBytes
    }
    return tooOld + bySize
}

/** One line of a log file: time, level letter, tag and message (a multi-line message keeps its lines). */
fun formatLogLine(time: String, level: LogLevel, tag: String, message: String): String =
    "$time ${level.name.first()}/$tag: $message\n"

/** An entry with a heading and a long text, such as a request to the model. */
fun formatLogBlock(time: String, level: LogLevel, tag: String, title: String, text: String): String =
    "$time ${level.name.first()}/$tag: ===== $title =====\n$text\n"
