package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.model.beforeRestoreFileName
import io.github.utubesummary.model.beforeRestoreInstant
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.model.toHistoryQuestion
import io.github.utubesummary.testutil.FakeHistoryQuestionRepository
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class RestoreSnapshotUseCaseTest {

    private val folder = FakeSyncFolder()
    private val clock = TestClock(now = 1_000L)

    /** One device with its own History and settings; all devices share the folder and the clock. */
    private inner class Device(scope: TestScope, val id: String) {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val history = FakeHistoryRepository()
        val questions = FakeHistoryQuestionRepository()
        val preferences = FakeUserPreferencesRepository()
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher, questions),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher, questions),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
        )
        val restore = RestoreSnapshotUseCase(history, folder, preferences, syncNow, clock, dispatcher, questions)

        suspend fun turnSyncOn() {
            preferences.setSyncSetup(enabled = true, folderUri = "content://tree", deviceId = id, deviceName = "Device $id")
        }

        fun links() = history.items.mapNotNull { it.sourceLink }.toSet()

        fun at(time: Long) {
            clock.now = time
            history.nowMillis = time
        }
    }

    private suspend fun TestScope.device(id: String) = Device(this, id).also { it.turnSyncOn() }

    private fun readSnapshot(name: String): SyncFile =
        (SyncFileCodec.decode(folder.files.getValue(name)) as SyncFileReadResult.Ok).file

    private val firstDay = snapshotFileName(LocalDate.of(1970, 1, 1))

    /** The name of the copy that a restore at [time] makes. */
    private fun copyAt(time: Long) = beforeRestoreFileName(Instant.ofEpochMilli(time))

    private fun beforeRestoreCopies() = folder.files.keys.filter { beforeRestoreInstant(it) != null }.sorted()

    /**
     * The story up to the restore: A has X and Y, both devices sync (the snapshot of the day holds X and Y). Then
     * Y is deleted and Z made on A, X is pinned on B, and both sync again.
     */
    private suspend fun TestScope.untilRestore(): Pair<Device, Device> {
        val a = device("aaaa")
        val b = device("bbbb")
        a.history.items += syncEntry("https://x", syncResult("x1", at = 100), id = "ax")
        a.history.items += syncEntry("https://y", syncResult("y1", at = 200), id = "ay")
        a.at(1_000)
        a.syncNow()
        b.at(1_000)
        b.syncNow()
        assertTrue(firstDay in folder.files)

        a.at(2_000)
        a.history.addSummary(syncEntry("https://z", syncResult("z1", at = 1_500), id = "az"))
        a.history.deleteSummary("ay")
        b.at(2_100)
        b.history.setPinned(b.history.items.first { it.sourceLink == "https://x" }.id, true)
        a.syncNow()
        b.syncNow()
        a.syncNow()
        assertEquals(setOf("https://x", "https://z"), a.links())
        assertEquals(canonical(a.history.items), canonical(b.history.items))
        return a to b
    }

    // --- the story ---

    @Test
    fun `a restore on one device makes the other devices follow`() = runTest {
        val (a, b) = untilRestore()
        a.at(3_000)

        val result = a.restore(readSnapshot(firstDay))

        assertTrue(result is RestoreResult.Restored)
        assertEquals(setOf("https://x", "https://y"), a.links())

        b.at(4_000)
        b.syncNow()
        a.at(4_100)
        a.syncNow()

        assertEquals(setOf("https://x", "https://y"), b.links(), "Z is gone and Y is back on the other device too")
        assertEquals(canonical(a.history.items), canonical(b.history.items))
        assertFalse(b.history.items.first { it.sourceLink == "https://x" }.pinned, "the pin of the snapshot wins")
    }

    @Test
    fun `a restore brings the questions of the snapshot back on every device and removes the others`() = runTest {
        val a = device("aaaa")
        val b = device("bbbb")
        a.history.items += syncEntry("https://x", syncResult("x1", at = 100), id = "ax")
        val inSnapshot = HistoryQuestion("0000000000000001", "link:https://x", "question 1", "answer 1", askedAt = 500)
        a.questions.add(inSnapshot)
        a.at(1_000)
        a.syncNow()
        b.at(1_000)
        b.syncNow()
        assertTrue(firstDay in folder.files)
        assertEquals(listOf(inSnapshot), readSnapshot(firstDay).questions.map { it.toHistoryQuestion() })

        // Afterwards a second question is asked on B and the first one is deleted on A.
        b.at(2_000)
        b.questions.add(HistoryQuestion("0000000000000002", "link:https://x", "question 2", "answer 2", askedAt = 2_000))
        a.at(2_100)
        a.questions.now = 2_100
        a.questions.delete("0000000000000001")
        a.syncNow()
        b.syncNow()
        a.syncNow()
        assertEquals(listOf("question 2"), a.questions.getAll().map { it.question })

        a.at(3_000)
        assertTrue(a.restore(readSnapshot(firstDay)) is RestoreResult.Restored)
        b.at(4_000)
        b.syncNow()
        a.at(4_100)
        a.syncNow()

        assertEquals(listOf("question 1"), a.questions.getAll().map { it.question })
        assertEquals(a.questions.getAll(), b.questions.getAll())
        val restored = a.questions.getAll().single()
        assertTrue(restored.id != "0000000000000001" && restored.askedAt > 3_000)
    }

    @Test
    fun `syncing again after a restore changes nothing`() = runTest {
        val (a, b) = untilRestore()
        a.at(3_000)
        a.restore(readSnapshot(firstDay))
        b.at(4_000)
        b.syncNow()
        a.at(4_100)
        a.syncNow()
        val settled = canonical(b.history.items)

        b.at(5_000)
        b.syncNow()
        a.at(5_100)
        a.syncNow()
        b.at(5_200)
        b.syncNow()

        assertEquals(settled, canonical(a.history.items))
        assertEquals(settled, canonical(b.history.items))
    }

    @Test
    fun `something made after the restore survives on every device`() = runTest {
        val (a, b) = untilRestore()
        a.at(3_000)
        a.restore(readSnapshot(firstDay))

        b.at(3_500)
        b.history.addSummary(syncEntry("https://w", syncResult("w1", at = 3_500), id = "bw"))
        b.syncNow()
        a.at(4_000)
        a.syncNow()

        assertEquals(setOf("https://x", "https://y", "https://w"), a.links())
        assertEquals(canonical(a.history.items), canonical(b.history.items))
    }

    @Test
    fun `an entry that was only on a device that had not synced yet is not lost`() = runTest {
        val (a, b) = untilRestore()
        b.at(2_500)
        b.history.addSummary(syncEntry("https://v", syncResult("v1", at = 2_500), id = "bv"))
        a.at(3_000)
        a.restore(readSnapshot(firstDay))

        b.at(4_000)
        b.syncNow()
        a.at(4_100)
        a.syncNow()

        assertTrue("https://v" in a.links() && "https://v" in b.links())
    }

    // --- the copy before the restore ---

    @Test
    fun `the History of before the restore is kept as a copy`() = runTest {
        val (a, _) = untilRestore()
        a.at(3_000)

        a.restore(readSnapshot(firstDay))

        val copy = readSnapshot(copyAt(3_000))
        assertEquals(setOf("https://x", "https://z"), copy.entries.mapNotNull { it.sourceLink }.toSet())
    }

    @Test
    fun `every restore makes its own copy and only the newest three are kept`() = runTest {
        val (a, _) = untilRestore()
        val snapshot = readSnapshot(firstDay)

        listOf(3_000L, 4_000L, 5_000L, 6_000L).forEach { time ->
            a.at(time)
            a.restore(snapshot)
        }

        assertEquals(listOf(copyAt(4_000), copyAt(5_000), copyAt(6_000)), beforeRestoreCopies())
    }

    @Test
    fun `the old single copy of an earlier version is deleted once there are three newer ones`() = runTest {
        val (a, _) = untilRestore()
        folder.plant("snapshot-before-restore.json", "old copy")
        val snapshot = readSnapshot(firstDay)

        listOf(3_000L, 4_000L, 5_000L).forEach { time ->
            a.at(time)
            a.restore(snapshot)
        }

        assertFalse("snapshot-before-restore.json" in folder.files)
        assertEquals(3, beforeRestoreCopies().size)
    }

    @Test
    fun `restoring the copy undoes a restore`() = runTest {
        val (a, b) = untilRestore()
        val before = canonical(a.history.items)
        a.at(3_000)
        a.restore(readSnapshot(firstDay))

        a.at(6_000)
        a.restore(readSnapshot(copyAt(3_000)))
        b.at(7_000)
        b.syncNow()
        a.at(7_100)
        a.syncNow()

        assertEquals(setOf("https://x", "https://z"), a.links())
        assertEquals(setOf("https://x", "https://z"), b.links())
        assertEquals(canonical(a.history.items), canonical(b.history.items))
        assertEquals(before.map { it.substringBefore("|") }.toSet(), canonical(a.history.items).map { it.substringBefore("|") }.toSet())
    }

    // --- when it cannot run ---

    @Test
    fun `a restore needs sync to be on`() = runTest {
        val a = Device(this, "aaaa")
        a.history.items += syncEntry("https://x", syncResult("x1", at = 100), id = "ax")

        val result = a.restore(SyncFile(deviceId = "d", deviceName = "n", writtenAt = 0))

        assertEquals(RestoreResult.NotEnabled, result)
        assertEquals(setOf("https://x"), a.links())
    }

    @Test
    fun `a restore while a sync runs waits and changes nothing`() = runTest {
        val a = device("aaaa")
        a.history.items += syncEntry("https://x", syncResult("x1", at = 100), id = "ax")
        val release = CompletableDeferred<Unit>()
        folder.onList = { release.await() }
        val running = launch(UnconfinedTestDispatcher(testScheduler)) { a.syncNow() }
        runCurrent()

        val result = a.restore(SyncFile(deviceId = "d", deviceName = "n", writtenAt = 0))
        release.complete(Unit)
        running.join()

        assertEquals(RestoreResult.Busy, result)
        assertEquals(setOf("https://x"), a.links())
        assertTrue(beforeRestoreCopies().isEmpty())
    }

    @Test
    fun `when the copy cannot be written nothing is restored`() = runTest {
        val (a, _) = untilRestore()
        val snapshot = readSnapshot(firstDay)
        val before = canonical(a.history.items)
        folder.failWrites = true
        a.at(3_000)

        val result = a.restore(snapshot)

        assertTrue(result is RestoreResult.Failed)
        assertEquals(before, canonical(a.history.items))
    }

    @Test
    fun `the result tells how many entries came back and how the sync went`() = runTest {
        val (a, _) = untilRestore()
        a.at(3_000)

        val result = a.restore(readSnapshot(firstDay)) as RestoreResult.Restored

        assertEquals(2, result.entries)
        assertTrue(result.syncOutcome is SyncOutcome.Synced)
    }
}
