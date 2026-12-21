package io.github.utubesummary.domain.logging

import io.github.utubesummary.model.LogLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class LogFilesTest {

    private val today = LocalDate.of(2026, 12, 21)

    private fun file(date: String, size: Long = 100) = LogFileInfo("app-$date.log", size)

    @Test
    fun `file names are made from the day and read back`() {
        assertEquals("app-2026-12-21.log", logFileName(today))
        assertEquals(today, logFileDate("app-2026-12-21.log"))
    }

    @Test
    fun `a file that is not a log of the app has no day`() {
        assertNull(logFileDate("notes.txt"))
        assertNull(logFileDate("app-2026-13-40.log"))
        assertNull(logFileDate("app-2026-12-21.log.txt"))
    }

    @Test
    fun `files older than the days to keep are deleted, today counts as the first day`() {
        val files = listOf(file("2026-12-13"), file("2026-12-14"), file("2026-12-20"), file("2026-12-21"))

        // 7 days: from 2026-12-15 to 2026-12-21.
        assertEquals(listOf("app-2026-12-13.log", "app-2026-12-14.log"), logFilesToDelete(files, today, 7, 1_000_000))
        // 1 day: only today stays.
        assertEquals(
            listOf("app-2026-12-13.log", "app-2026-12-14.log", "app-2026-12-20.log"),
            logFilesToDelete(files, today, 1, 1_000_000),
        )
    }

    @Test
    fun `the oldest files go first when the files are together too large`() {
        val files = listOf(file("2026-12-19", 400), file("2026-12-20", 400), file("2026-12-21", 400))

        assertEquals(listOf("app-2026-12-19.log"), logFilesToDelete(files, today, 30, keepBytes = 900))
        assertEquals(
            listOf("app-2026-12-19.log", "app-2026-12-20.log"),
            logFilesToDelete(files, today, 30, keepBytes = 500),
        )
    }

    @Test
    fun `the newest file stays even when it alone is larger than the limit`() {
        val files = listOf(file("2026-12-20", 100), file("2026-12-21", 5_000))

        assertEquals(listOf("app-2026-12-20.log"), logFilesToDelete(files, today, 30, keepBytes = 1_000))
    }

    @Test
    fun `other files in the folder are never deleted`() {
        val files = listOf(LogFileInfo("photo.jpg", 9_000_000), LogFileInfo("app-2020-01-01.log.bak", 10), file("2026-12-21"))

        assertTrue(logFilesToDelete(files, today, 7, 1_000).isEmpty())
    }

    @Test
    fun `a line has the time, the level letter, the tag and the message`() {
        assertEquals(
            "2026-12-21 10:47:03.123 W/Sync: failed\n",
            formatLogLine("2026-12-21 10:47:03.123", LogLevel.WARNING, "Sync", "failed"),
        )
        assertEquals(
            "2026-12-21 10:47:03.123 D/LlmRequest: ===== Summary request =====\nbody\n",
            formatLogBlock("2026-12-21 10:47:03.123", LogLevel.DEBUG, "LlmRequest", "Summary request", "body"),
        )
    }
}
