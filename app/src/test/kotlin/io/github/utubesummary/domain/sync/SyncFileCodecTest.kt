package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.SYNC_FORMAT_VERSION
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SyncEntry
import io.github.utubesummary.model.SyncDeletion
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncFooter
import io.github.utubesummary.model.SyncHeader
import io.github.utubesummary.model.SyncProfile
import io.github.utubesummary.model.SyncProfileDeletion
import io.github.utubesummary.model.SyncQuestion
import io.github.utubesummary.model.SyncQuestionDeletion
import io.github.utubesummary.model.isSyncFileName
import io.github.utubesummary.model.syncFileDeviceId
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toHistoryQuestion
import io.github.utubesummary.model.toHistorySummary
import io.github.utubesummary.model.toSyncEntry
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import kotlinx.serialization.json.Json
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
    fun `the file is readable text with one JSON object per line and a last line that closes it`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry()))
        val lines = text.trimEnd().lines()

        assertEquals(3, lines.size)
        assertTrue(lines.first().contains("\"format\":$SYNC_FORMAT_VERSION"))
        assertTrue(lines.first().contains("\"deviceName\":\"Phone\""))
        assertTrue(lines.first().contains("\"app\":\"utubesummary\""))
        assertTrue(lines[1].startsWith("{\"entry\":"))
        assertTrue(lines.last().startsWith("{\"end\":"))
        assertTrue(lines.all { it.startsWith("{") && it.endsWith("}") })
    }

    @Test
    fun `deletions and profiles survive writing and reading`() {
        val source = file(entry.toSyncEntry()).copy(
            deletions = listOf(SyncDeletion("link:https://a", "", 5L), SyncDeletion("link:https://b", "p||SHORT", 6L)),
            profiles = listOf(SyncProfile("p1", "Mine", "prompt", true, 7L)),
            profileDeletions = listOf(SyncProfileDeletion("p2", 8L)),
        )

        val read = (SyncFileCodec.decode(SyncFileCodec.encode(source)) as SyncFileReadResult.Ok).file

        assertEquals(source.deletions, read.deletions)
        assertEquals(source.profiles, read.profiles)
        assertEquals(source.profileDeletions, read.profileDeletions)
        assertEquals(1, read.entries.size)
    }

    @Test
    fun `a file of the old format, one JSON object, is still read`() {
        val oldJson = Json { prettyPrint = true; encodeDefaults = true }
        val old = oldJson.encodeToString(SyncFile.serializer(), file(entry.toSyncEntry()).copy(format = 1))

        val read = SyncFileCodec.decode(old)

        assertTrue(read is SyncFileReadResult.Ok)
        assertEquals("Phone", (read as SyncFileReadResult.Ok).file.deviceName)
        assertEquals(1, read.file.entries.size)
    }

    @Test
    fun `a line of a kind this version does not know is skipped`() {
        // A file of a later version: its footer counts what it wrote, and it has no digest this version needs to check.
        val header = SyncFileCodec.encode(file()).lines().first()
        val text = listOf(
            header,
            "{\"future\":{\"x\":1}}",
            "{\"end\":{\"entries\":0,\"deletions\":0,\"profiles\":0,\"profileDeletions\":0,\"digest\":\"\"}}",
        ).joinToString("\n")

        assertTrue(SyncFileCodec.decode(text) is SyncFileReadResult.Ok)
    }

    @Test
    fun `a file of a newer format is reported, not read`() {
        val text = SyncFileCodec.encode(file()).replace("\"format\":$SYNC_FORMAT_VERSION", "\"format\":99")

        val read = SyncFileCodec.decode(text)

        assertEquals(SyncFileReadResult.TooNew(version = 99, deviceName = "Phone"), read)
    }

    @Test
    fun `anything else is invalid`() {
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(""))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("not json"))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("[]"))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode("{\"format\": 1}"))
        assertEquals(
            SyncFileReadResult.Invalid,
            SyncFileCodec.decode(SyncFileCodec.encode(file()).replace("utubesummary", "other-app")),
        )
        assertEquals(
            SyncFileReadResult.Invalid,
            SyncFileCodec.decode(SyncFileCodec.encode(file()).replace("\"deviceName\":\"Phone\",", "")),
        )
    }

    @Test
    fun `a file that was cut off is invalid`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry(), entry.copy(sourceLink = "https://example.com/b").toSyncEntry()))
        val lines = text.trimEnd().lines()

        // Without its last line.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(lines.dropLast(1).joinToString("\n")))
        // Cut in the middle of an entry.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(text.take(text.indexOf("\"summary\"") + 10)))
        // Only the first line.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(lines.first()))
    }

    @Test
    fun `a file that lost an entry or was changed is invalid`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry(), entry.copy(sourceLink = "https://example.com/b").toSyncEntry()))
        val lines = text.trimEnd().lines()

        // An entry line is missing: the counts of the last line do not match.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode((lines.take(1) + lines.drop(2)).joinToString("\n")))
        // An entry line was altered: the digest of the last line does not match.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(text.replace("first", "fxrst")))
        // Something follows the last line.
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(text + "{\"entry\":{}}\n"))
    }

    @Test
    fun `the footer says what was written and does not depend on the time`() {
        val one = SyncFileCodec.encode(file(entry.toSyncEntry()))
        val later = SyncFileCodec.encode(file(entry.toSyncEntry()).copy(writtenAt = 5_000L))
        val renamed = SyncFileCodec.encode(file(entry.toSyncEntry()).copy(deviceName = "Tablet"))
        val other = SyncFileCodec.encode(file(entry.toSyncEntry(), entry.copy(sourceLink = "https://example.com/b").toSyncEntry()))

        val footer = SyncFileCodec.readFooter(one.reader().buffered())!!

        assertEquals(1, footer.entries)
        assertEquals(footer, SyncFileCodec.readFooter(later.reader().buffered()))
        assertNotEquals(footer, SyncFileCodec.readFooter(renamed.reader().buffered()))
        assertNotEquals(footer, SyncFileCodec.readFooter(other.reader().buffered()))
        assertNull(SyncFileCodec.readFooter("{\n  \"format\": 1\n}".reader().buffered()))
    }

    @Test
    fun `writing to nowhere gives the same footer as writing a file`() {
        val written = StringBuilder()
        val header = SyncHeader(deviceId = "dev1", deviceName = "Phone", writtenAt = 1L)
        val writer = SyncFileWriter(written, header)
        writer.entry(entry.toSyncEntry())
        val real = writer.finish()
        val dry = SyncFileWriter(DiscardingAppendable, header).also { it.entry(entry.toSyncEntry()) }.finish()

        assertEquals(real, dry)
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

    @Test
    fun `only a plain device file name carries a device id, not a copy of it`() {
        assertEquals("abc123", syncFileDeviceId("history-abc123.json"))
        assertEquals(null, syncFileDeviceId("history-abc (1).json"))
        assertEquals(null, syncFileDeviceId("history-abc copy.json"))
        assertEquals(null, syncFileDeviceId("history-abc.json.json"))
        assertEquals(null, syncFileDeviceId("history-.json"))
    }

    private val question = SyncQuestion(
        id = "0f3a9c2b7d1e4a65",
        entryKey = "video:yt:dQw4w9WgXcQ",
        question = "What is the chorus about?",
        answer = "It promises \u2026",
        askedAt = 1_780_000_200_000,
        provider = "OPENAI",
        model = "gpt-x",
        fromSummary = true,
    )
    private val questionDeletion = SyncQuestionDeletion("aaaaaaaaaaaaaaaa", "video:yt:dQw4w9WgXcQ", 1_780_000_300_000)

    private fun fileWithQuestions() = file(entry.toSyncEntry()).copy(
        questions = listOf(question),
        questionDeletions = listOf(questionDeletion),
    )

    @Test
    fun `questions and question deletions survive writing and reading`() {
        val read = (SyncFileCodec.decode(SyncFileCodec.encode(fileWithQuestions())) as SyncFileReadResult.Ok).file

        assertEquals(listOf(question), read.questions)
        assertEquals(listOf(questionDeletion), read.questionDeletions)
        assertEquals(1, read.entries.size)
    }

    @Test
    fun `the new lines come after the profiles and before the last line, and the footer counts them`() {
        val lines = SyncFileCodec.encode(fileWithQuestions()).trimEnd().lines()

        assertTrue(lines[2].startsWith("{\"question\":"))
        assertTrue(lines[3].startsWith("{\"questionDeletion\":"))
        assertTrue(lines.last().contains("\"questions\":1") && lines.last().contains("\"questionDeletions\":1"))
    }

    @Test
    fun `a reader that does not know the question lines still verifies the digest`() {
        // What the app before 0.13.0 does: it counts only the kinds it knows and digests every line, known or not.
        val lines = SyncFileCodec.encode(fileWithQuestions()).trimEnd().lines()
        val body = lines.drop(1).dropLast(1)
        val header = Json.parseToJsonElement(lines.first()).toString()
        assertTrue(header.contains("dev1"))
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update("dev1\nPhone\n".toByteArray())
        body.forEach { digest.update((it + "\n").toByteArray()) }
        val expected = digest.digest().joinToString("") { "%02x".format(it) }

        val footer = Json { ignoreUnknownKeys = true }.parseToJsonElement(lines.last())
        assertTrue(footer.toString().contains(expected))
        // Only the known kinds are counted by such a reader: one entry, no deletion, no profile.
        assertEquals(1, body.count { it.startsWith("{\"entry\":") })
        assertEquals(2, body.count { it.startsWith("{\"question") })
    }

    @Test
    fun `a file without question lines has no question counts and reads as before`() {
        val text = SyncFileCodec.encode(file(entry.toSyncEntry()))
        val read = (SyncFileCodec.decode(text) as SyncFileReadResult.Ok).file

        assertTrue(read.questions.isEmpty() && read.questionDeletions.isEmpty())
        assertEquals(SyncFooter(entries = 1, digest = SyncFileCodec.readFooter(java.io.BufferedReader(java.io.StringReader(text)))!!.digest),
            SyncFileCodec.readFooter(java.io.BufferedReader(java.io.StringReader(text))))
    }

    @Test
    fun `a question line that breaks the rules makes the file invalid`() {
        val lines = SyncFileCodec.encode(fileWithQuestions()).trimEnd().lines().toMutableList()
        val noAnswer = lines[2].replace("\"answer\":\"It promises \u2026\",", "")
        val wrongType = lines[2].replace("\"askedAt\":1780000200000", "\"askedAt\":\"yesterday\"")
        assertNotEquals(lines[2], noAnswer)
        assertNotEquals(lines[2], wrongType)

        // Their digest does not matter: a line that cannot be read is invalid by itself.
        for (broken in listOf(noAnswer, wrongType)) {
            val text = (lines.take(2) + broken + lines.drop(3)).joinToString("\n")
            assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(text))
        }
    }

    @Test
    fun `a file that lost a question line or has the wrong question count is invalid`() {
        val lines = SyncFileCodec.encode(fileWithQuestions()).trimEnd().lines()

        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode((lines.take(2) + lines.drop(3)).joinToString("\n")))
        assertEquals(SyncFileReadResult.Invalid, SyncFileCodec.decode(lines.joinToString("\n").replace("\"questions\":1", "\"questions\":2")))
    }

    @Test
    fun `an entry key written by an older version is read as it is now`() {
        val old = question.copy(entryKey = "link:https://youtu.be/dQw4w9WgXcQ?si=x").toHistoryQuestion()

        assertEquals("video:yt:dQw4w9WgXcQ", old.entryKey)
    }
}
