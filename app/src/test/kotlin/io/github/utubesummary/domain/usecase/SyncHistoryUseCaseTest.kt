package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.SYNC_FORMAT_VERSION
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncNotice
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toSyncEntry
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Three simulated devices share one folder. Each has its own History (a fake repository) and syncs
 * through the same use case the app uses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncHistoryUseCaseTest {

    private val folder = FakeSyncFolder()
    private val clock = TestClock(now = 1_000_000L)
    private val a = "https://example.com/a"
    private val b = "https://example.com/b"

    private inner class Device(val id: String, val name: String, scope: TestScope) {
        val history = FakeHistoryRepository()
        val preferences = FakeUserPreferencesRepository()
        val device = SyncDevice(id, name)
        private val useCase =
            SyncHistoryUseCase(history, preferences, folder, clock, UnconfinedTestDispatcher(scope.testScheduler))

        suspend fun sync(): SyncOutcome = useCase(device)

        val state get() = canonical(history.items)
    }

    @Test
    fun `an entry made on one device reaches the others`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")

        assertEquals(SyncOutcome.Synced(added = 0, removed = 0), phone.sync())
        assertEquals(SyncOutcome.Synced(added = 1, removed = 0), tablet.sync())

        assertEquals(phone.state, tablet.state)
        assertEquals(listOf(syncFileName("phone"), syncFileName("tablet")), folder.files.keys.toList().sorted())
    }

    @Test
    fun `three devices converge after everyone has synced twice`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet1 = Device("t1", "Tablet 1", this)
        val tablet2 = Device("t2", "Tablet 2", this)
        phone.history.items += syncEntry(a, syncResult("a-phone", at = 10), id = "p1")
        tablet1.history.items += syncEntry(a, syncResult("a-tablet", at = 20, profile = "quick_brief"), id = "t1")
        tablet1.history.items += syncEntry(b, syncResult("b", at = 5), id = "t2", pinned = true, pinnedAt = 6)
        tablet2.history.items += syncEntry("https://example.com/c", syncResult("c", at = 7), id = "u1")

        listOf(phone, tablet1, tablet2, phone, tablet1, tablet2).forEach { it.sync() }

        assertEquals(phone.state, tablet1.state)
        assertEquals(tablet1.state, tablet2.state)
        assertEquals(3, phone.history.items.size)
        assertTrue(phone.history.items.single { historyEntryKey(it) == "link:$b" }.pinned)
        assertEquals(
            listOf("a-tablet"),
            phone.history.items.single { historyEntryKey(it) == "link:$a" }.allResultsOldestFirst().map { it.summary },
        )
    }

    @Test
    fun `a deletion travels to the other devices`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")
        phone.sync()
        tablet.sync()

        clock.now += 1000
        phone.history.nowMillis = clock.now
        phone.history.deleteSummary("p1")
        phone.sync()
        val outcome = tablet.sync()

        assertEquals(SyncOutcome.Synced(added = 0, removed = 1), outcome)
        assertTrue(tablet.history.items.isEmpty())
        assertTrue(tablet.history.deletions.isEmpty(), "a deletion that came from another device is not recorded as ours")
    }

    @Test
    fun `a stale device does not bring a deleted entry back`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")
        phone.sync()
        tablet.sync()

        clock.now += 1000
        phone.history.nowMillis = clock.now
        phone.history.deleteSummary("p1")
        phone.sync()
        // The tablet still holds the entry in its file and only now syncs.
        tablet.sync()
        phone.sync()

        assertTrue(phone.history.items.isEmpty())
        assertTrue(tablet.history.items.isEmpty())
    }

    @Test
    fun `a summary made after the deletion brings the entry back`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.history.items += syncEntry(a, syncResult("old", at = 10), id = "p1")
        phone.sync()
        tablet.sync()
        clock.now += 1000
        phone.history.nowMillis = clock.now
        phone.history.deleteSummary("p1")
        phone.sync()

        tablet.history.items.clear()
        tablet.history.items += syncEntry(a, syncResult("new", at = clock.now + 500), id = "t9")
        tablet.sync()
        phone.sync()

        assertEquals(listOf("new"), phone.history.items.single().allResultsOldestFirst().map { it.summary })
        assertEquals(phone.state, tablet.state)
    }

    @Test
    fun `the own file is written only when something changed`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")

        phone.sync()
        clock.now += 5_000
        phone.sync()
        assertEquals(1, folder.writes.size)

        phone.history.items += syncEntry(b, syncResult("another", at = 20), id = "p2")
        phone.sync()
        assertEquals(2, folder.writes.size)
    }

    @Test
    fun `a file of a newer version is reported and the others are still merged`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")
        phone.sync()
        val newer = SyncFileCodec.encode(SyncFile(deviceId = "future", deviceName = "New tablet", writtenAt = 1L))
            .replace("\"format\":$SYNC_FORMAT_VERSION", "\"format\":${SYNC_FORMAT_VERSION + 1}")
        folder.plant(syncFileName("future"), newer)

        val outcome = tablet.sync()

        assertEquals(
            SyncOutcome.Synced(added = 1, removed = 0, notices = listOf(SyncNotice.NewerVersion("New tablet"))),
            outcome,
        )
        assertEquals(1, tablet.history.items.size)
    }

    @Test
    fun `a damaged file is skipped with a notice`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")
        folder.plant(syncFileName("broken"), "{ this is not a sync file")

        val outcome = phone.sync()

        assertEquals(
            SyncOutcome.Synced(
                added = 0,
                removed = 0,
                notices = listOf(SyncNotice.UnreadableFile(syncFileName("broken"))),
            ),
            outcome,
        )
        assertTrue(syncFileName("phone") in folder.files)
    }

    @Test
    fun `other files in the folder are ignored`() = runTest {
        val phone = Device("phone", "Phone", this)
        folder.plant("notes.txt", "hello")
        folder.plant("history-backup.json.tmp", "x")

        assertEquals(SyncOutcome.Synced(added = 0, removed = 0), phone.sync())
    }

    @Test
    fun `an unreachable folder fails the sync and changes nothing`() = runTest {
        val phone = Device("phone", "Phone", this)
        val entry = syncEntry(a, syncResult("summary", at = 10), id = "p1")
        phone.history.items += entry
        folder.unreachable = true

        val outcome = phone.sync()

        assertTrue(outcome is SyncOutcome.Failed)
        assertEquals(listOf(entry), phone.history.items)
        assertTrue(folder.writes.isEmpty())
    }

    @Test
    fun `a copy of a device file that a cloud drive made is reported and not merged`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        tablet.history.items += syncEntry(a, syncResult("from the tablet", at = 10), id = "t1")
        tablet.sync()
        // A copy with entries that the real file does not have must not be merged.
        val copy = SyncFileCodec.encode(
            SyncFile(deviceId = "tablet", deviceName = "Tablet", writtenAt = 5, entries = listOf(syncEntry(b, syncResult("copy only", at = 20)).toSyncEntry()))
        )
        folder.plant("history-tablet (1).json", copy)

        val outcome = phone.sync()

        assertEquals(
            SyncOutcome.Synced(added = 1, removed = 0, notices = listOf(SyncNotice.DuplicateFile("history-tablet (1).json"))),
            outcome,
        )
        assertEquals(setOf(historyEntryKey(syncEntry(a, syncResult("x", at = 1)))), phone.history.items.mapNotNull { historyEntryKey(it) }.toSet())
    }

    @Test
    fun `a copy of this device's own file is reported too`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.sync()
        folder.plant("history-phone copy.json", folder.files.getValue(syncFileName("phone")))

        val outcome = phone.sync()

        assertEquals(
            SyncOutcome.Synced(added = 0, removed = 0, notices = listOf(SyncNotice.DuplicateFile("history-phone copy.json"))),
            outcome,
        )
    }

    @Test
    fun `a file whose header names another device than its file name is reported as a copy`() = runTest {
        val phone = Device("phone", "Phone", this)
        folder.plant(syncFileName("tablet"), SyncFileCodec.encode(SyncFile(deviceId = "someoneelse", deviceName = "X", writtenAt = 1)))

        val outcome = phone.sync()

        assertEquals(
            SyncOutcome.Synced(added = 0, removed = 0, notices = listOf(SyncNotice.DuplicateFile(syncFileName("tablet")))),
            outcome,
        )
    }

    @Test
    fun `a device whose clock is ahead is reported`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        tablet.history.items += syncEntry(a, syncResult("t", at = 10), id = "t1")
        clock.now = 1_000_000L + 3_600_000L
        tablet.sync()
        clock.now = 1_000_000L

        val outcome = phone.sync()

        assertEquals(
            SyncOutcome.Synced(added = 1, removed = 0, notices = listOf(SyncNotice.ClockAhead("Tablet", 60))),
            outcome,
        )
    }

    @Test
    fun `a small difference between the clocks is not reported`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        tablet.history.items += syncEntry(a, syncResult("t", at = 10), id = "t1")
        clock.now = 1_000_000L + 5 * 60_000L
        tablet.sync()
        clock.now = 1_000_000L

        assertEquals(SyncOutcome.Synced(added = 1, removed = 0, notices = emptyList()), phone.sync())
    }

    @Test
    fun `a device whose clock is behind cannot be told from an idle one and is not reported`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        tablet.history.items += syncEntry(a, syncResult("t", at = 10), id = "t1")
        clock.now = 1_000_000L - 3_600_000L
        tablet.sync()
        clock.now = 1_000_000L

        assertEquals(SyncOutcome.Synced(added = 1, removed = 0, notices = emptyList()), phone.sync())
    }

    @Test
    fun `deletions are remembered for a year and forgotten after that`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.history.items += syncEntry(a, syncResult("summary", at = 10), id = "p1")
        phone.history.nowMillis = clock.now
        phone.history.deleteSummary("p1")
        phone.sync()
        assertTrue(readFile("phone").deletions.isNotEmpty())

        clock.now += HISTORY_DELETION_RETENTION_MILLIS + 1
        phone.sync()

        assertTrue(phone.history.deletions.isEmpty())
        assertTrue(readFile("phone").deletions.isEmpty())
    }

    @Test
    fun `renaming a device rewrites its file under the same name`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.sync()
        val renamed = SyncHistoryUseCase(phone.history, phone.preferences, folder, clock, UnconfinedTestDispatcher(testScheduler))

        renamed(SyncDevice("phone", "Old phone"))

        assertEquals(1, folder.files.size)
        assertEquals("Old phone", readFile("phone").deviceName)
    }

    private fun readFile(deviceId: String): SyncFile =
        (SyncFileCodec.decode(folder.files.getValue(syncFileName(deviceId))) as SyncFileReadResult.Ok).file

    // --- profiles ---

    private suspend fun Device.setProfiles(vararg entries: ProfileEntry, deletions: List<ProfileDeletion> = emptyList()) =
        preferences.updateProfileSync { ProfileSyncState(entries.toList(), deletions) }

    private fun Device.profiles() = preferences.prefs.value.profileEntries

    @Test
    fun `a profile made on one device reaches the others`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.setProfiles(ProfileEntry("mine", "Mine", "my prompt", updatedAt = 100))

        phone.sync()
        tablet.sync()

        assertEquals(listOf("my prompt"), tablet.profiles().map { it.basePrompt })
    }

    @Test
    fun `the newest edit of a profile wins on every device`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.setProfiles(ProfileEntry("p", "P", "old", updatedAt = 100))
        tablet.setProfiles(ProfileEntry("p", "P", "new", updatedAt = 200))

        phone.sync()
        tablet.sync()
        phone.sync()

        assertEquals(listOf("new"), phone.profiles().map { it.basePrompt })
        assertEquals(listOf("new"), tablet.profiles().map { it.basePrompt })
    }

    @Test
    fun `a deleted profile disappears on the other devices and an edit afterwards brings it back`() = runTest {
        val phone = Device("phone", "Phone", this)
        val tablet = Device("tablet", "Tablet", this)
        phone.setProfiles(ProfileEntry("p", "P", "text", updatedAt = 100))
        phone.sync()
        tablet.sync()
        assertEquals(1, tablet.profiles().size)

        tablet.setProfiles(deletions = listOf(ProfileDeletion("p", 500)))
        tablet.sync()
        phone.sync()
        assertTrue(phone.profiles().isEmpty())

        phone.setProfiles(ProfileEntry("p", "P", "again", updatedAt = 900))
        phone.sync()
        tablet.sync()
        assertEquals(listOf("again"), tablet.profiles().map { it.basePrompt })
    }

    @Test
    fun `the file of a device holds its profiles and is not rewritten when nothing changed`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.setProfiles(ProfileEntry("p", "P", "text", updatedAt = 100), deletions = listOf(ProfileDeletion("q", 50)))
        phone.sync()

        val file = (SyncFileCodec.decode(folder.files.getValue(syncFileName("phone"))) as SyncFileReadResult.Ok).file
        assertEquals(listOf("p"), file.profiles.map { it.id })
        assertEquals(listOf("q"), file.profileDeletions.map { it.id })

        val writes = folder.writes.size
        phone.sync()
        assertEquals(writes, folder.writes.size)
    }

    // --- the same videos under different link forms (a copy made by an import has no profile or model) ---

    @Test
    fun `videos stored under another link form are not doubled by a sync`() = runTest {
        val phone = Device("phone", "Phone", this)
        val other = Device("old-debug-app", "Debug app", this)
        val ids = listOf("dQw4w9WgXcQ", "aaaaaaaaaaa", "bbbbbbbbbbb")
        ids.forEachIndexed { index, id ->
            val time = 1_000L + index
            phone.history.items += syncEntry(
                "https://youtu.be/$id?si=share",
                syncResult("Evaluation of video $index", at = time, profile = "technical_content_evaluator")
                    .copy(provider = "nvidia", model = "nemotron"),
                id = "phone-$index",
            )
            other.history.items += syncEntry(
                "https://www.youtube.com/watch?v=$id",
                syncResult("Evaluation of video $index", at = time, language = null).copy(length = SummaryLength.NONE),
                id = "other-$index",
            )
        }
        other.sync()

        phone.sync()
        val afterFirst = phone.state
        phone.sync()

        assertEquals(3, phone.history.items.size)
        assertTrue(phone.history.items.all { entry -> entry.allResultsOldestFirst().size == 1 })
        assertTrue(phone.history.items.all { it.activeResult?.model == "nemotron" })
        assertEquals(afterFirst, phone.state)
    }

    @Test
    fun `entries that were already doubled on this device are joined by the next sync`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.history.items += syncEntry("https://youtu.be/dQw4w9WgXcQ?si=a", syncResult("one", at = 10, profile = "quick_brief"), id = "one")
        phone.history.items += syncEntry("https://www.youtube.com/watch?v=dQw4w9WgXcQ", syncResult("two", at = 20, profile = "critical_analyst"), id = "two")

        phone.sync()

        assertEquals(1, phone.history.items.size)
        assertEquals(listOf("two"), phone.history.items.single().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `an old copy made by an import is replaced by the newer real summary of the same video`() = runTest {
        val phone = Device("phone", "Phone", this)
        phone.history.items += syncEntry("https://www.youtube.com/watch?v=dQw4w9WgXcQ", syncResult("imported", at = 0), id = "imp")
        phone.history.items += syncEntry(
            "https://youtube.com/watch?v=dQw4w9WgXcQ&is=abc",
            syncResult("real", at = 700, profile = "default").copy(provider = "nvidia", model = "m"),
            id = "real",
        )

        phone.sync()
        val afterFirst = phone.state
        phone.sync()

        assertEquals(1, phone.history.items.size)
        assertEquals(listOf("real"), phone.history.items.single().allResultsOldestFirst().map { it.summary })
        assertEquals(afterFirst, phone.state)
    }
}
