package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SYNC_FORMAT_VERSION
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SyncEntry
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.isSyncFileName
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toHistorySummary
import io.github.utubesummary.model.toSyncEntry
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncFileCodecTest {

    private val entry = syncEntry(
        "https://example.com/a",
        syncResult("first", at = 10, profile = "quick_brief", language = "fr"),
        syncResult("second", at = 20, length = SummaryLength.LONG)
            .copy(
                overview = "overview", keyPoints = listOf("one", "two"), tags = listOf("t"),
                provider = "OPENAI", model = "gpt", profileName = "Name", sourceFingerprint = "abc123",
            ),
        id = "x",
        pinned = true,
        pinnedAt = 30,
    )

    private fun file(vararg entries: SyncEntry) =
        SyncFile(deviceId = "dev1", deviceName = "Phone", writtenAt = 99L, entries = entries.toList())

    @Test
    fun `an entry survives writing and reading`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry()))

        val read = (SyncFileCodec.decode(text) as SyncFileReadResult.Ok).file

        assertEquals("Phone", read.deviceName)
        assertEquals(canonical(listOf(entry)), canonical(read.entries.map { it.toHistorySummary()!! }))
        assertEquals(entry.title, read.entries.single().toHistorySummary()!!.title)
    }

    @Test
    fun `the file is readable JSON with a version and the device name`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry()))

        assertTrue(text.contains("\"format\": $SYNC_FORMAT_VERSION"))
        assertTrue(text.contains("\"deviceName\": \"Phone\""))
        assertTrue(text.contains("\"app\": \"utubesummary\""))
        assertTrue(text.contains("\n"))
    }

    @Test
    fun `unknown fields are ignored`() {
        val text = SyncFileCodec.encode(file()).replace("\"entries\"", "\"future\": 1,\n  \"entries\"")

        assertTrue(SyncFileCodec.decode(text) is SyncFileReadResult.Ok)
    }

    @Test
    fun `a file of a newer format is reported, not read`() {
        val text = SyncFileCodec.encode(file()).replace("\"format\": $SYNC_FORMAT_VERSION", "\"format\": 99")

        val read = SyncFileCodec.decode(text)

        assertEquals(SyncFileReadResult.TooNew(version = 99, deviceName = "Phone"), read)
    }

    @Test
    fun `anything else is invalid`() {
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("not json"))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("[]"))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("{\"format\": 1}"))
        assertEquals(
            SyncFileReadResult.Invalid,
            SyncFileCodec.decode(SyncFileCodec.encode(file()).replace("utubesummary", "other-app")),
        )
        assertEquals(
            SyncFileReadResult.Invalid,
            SyncFileCodec.decode(SyncFileCodec.encode(file()).replace("\"deviceName\": \"Phone\",", "")),
        )
    }

    @Test
    fun `an entry with an unknown type or length is skipped, not guessed`() {
        val syncEntry = entry.toSyncEntry()

        assertNull(syncEntry.copy(type = "HOLOGRAM").toHistorySummary())
        assertNull(syncEntry.copy(length = "HUGE").toHistorySummary())
        assertNull(syncEntry.copy(results = emptyList()).toHistorySummary())
        assertNull(syncEntry.copy(results = syncEntry.results.map { it.copy(length = "HUGE") }).toHistorySummary())
    }

    @Test
    fun `device file names are recognised`() {
        assertEquals("history-abc.json", syncFileName("abc"))
        assertTrue(isSyncFileName("history-abc.json"))
        assertFalse(isSyncFileName("history-.json"))
        assertFalse(isSyncFileName("notes.json"))
        assertFalse(isSyncFileName("history-abc.json.tmp"))
    }
}
