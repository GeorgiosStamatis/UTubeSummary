package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.model.SNAPSHOT_BEFORE_RESTORE_FILE
import io.github.utubesummary.model.beforeRestoreFileName
import io.github.utubesummary.model.SnapshotSource
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotUseCasesTest {

    private val folder = FakeSyncFolder()
    private val backupFolder = FakeSyncFolder()
    private val history = FakeHistoryRepository()
    private val device = SyncDevice("d1", "Phone")
    private val today = LocalDate.of(2026, 11, 29)
    private val clock = TestClock(now = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 10 * 3_600_000L)

    private fun TestScope.dispatcher() = UnconfinedTestDispatcher(testScheduler)

    private fun TestScope.snapshotUseCase() = SnapshotHistoryUseCase(history, folder, clock, dispatcher())

    private fun daily(date: LocalDate) = snapshotFileName(date)

    private fun snapshotFiles() = folder.files.keys.filter { it.startsWith("snapshot-") }

    // --- the daily snapshot ---

    @Test
    fun `a snapshot holds the History of the day`() = runTest {
        history.items += syncEntry("https://a", syncResult("a", at = 10), id = "x")
        history.items += syncEntry(null, syncResult("note", at = 20), id = "no-source")

        snapshotUseCase()(device)

        val file = (SyncFileCodec.decode(folder.files.getValue(daily(today))) as SyncFileReadResult.Ok).file
        assertEquals(listOf("link:https://a"), file.entries.map { "link:${it.sourceLink}" })
        assertEquals("Phone", file.deviceName)
        assertEquals("d1", file.deviceId)
        assertTrue(file.deletions.isEmpty())
    }

    @Test
    fun `there is one snapshot a day`() = runTest {
        val useCase = snapshotUseCase()

        useCase(device)
        useCase(device)

        assertEquals(1, folder.writes.count { it == daily(today) })
    }

    @Test
    fun `a snapshot of another device counts for the day`() = runTest {
        folder.plant(daily(today), "written by the tablet")

        snapshotUseCase()(device)

        assertTrue(folder.writes.isEmpty())
        assertEquals("written by the tablet", folder.files.getValue(daily(today)))
    }

    @Test
    fun `the next day brings a new snapshot`() = runTest {
        val useCase = snapshotUseCase()
        useCase(device)

        clock.now += 24 * 3_600_000L
        useCase(device)

        assertEquals(setOf(daily(today), daily(today.plusDays(1))), snapshotFiles().toSet())
    }

    @Test
    fun `old snapshots that are no longer kept are deleted`() = runTest {
        (11..19).forEach { folder.plant(daily(LocalDate.of(2026, 11, it)), "old") }
        folder.plant("history-abc.json", "device file")

        snapshotUseCase()(device)

        val expected = (listOf(29) + (18..19).toList()).map { daily(LocalDate.of(2026, 11, it)) }
        assertEquals(expected.toSet(), snapshotFiles().toSet())
        assertTrue("history-abc.json" in folder.files, "device files are never touched")
    }

    @Test
    fun `copies of a snapshot that a cloud drive made are deleted`() = runTest {
        folder.plant(daily(today), "today")
        folder.plant("snapshot-2026-11-29 (1).json", "copy")
        folder.plant("snapshot-2026-11-29 copy.json", "copy")
        folder.plant(beforeRestoreFileName(Instant.ofEpochSecond(1_700_000_000)), "restore copy")

        snapshotUseCase()(device)

        assertEquals(
            setOf(daily(today), beforeRestoreFileName(Instant.ofEpochSecond(1_700_000_000))),
            folder.files.keys.toSet(),
        )
    }

    @Test
    fun `the copy before the last restore is not deleted by the retention`() = runTest {
        folder.plant(SNAPSHOT_BEFORE_RESTORE_FILE, "safety copy")
        (1..9).forEach { folder.plant(daily(LocalDate.of(2026, 11, it)), "old") }

        snapshotUseCase()(device)

        assertTrue(SNAPSHOT_BEFORE_RESTORE_FILE in folder.files)
    }

    @Test
    fun `a folder that cannot be written does not make the snapshot throw`() = runTest {
        folder.failWrites = true

        snapshotUseCase()(device)

        assertTrue(snapshotFiles().isEmpty())
    }

    @Test
    fun `an unreachable folder does not make the snapshot throw`() = runTest {
        folder.unreachable = true

        snapshotUseCase()(device)

        assertTrue(folder.files.isEmpty())
    }

    // --- listing ---

    @Test
    fun `the list shows the copies made before a restore first, newest first, and then the days, newest first`() = runTest {
        val older = beforeRestoreFileName(Instant.parse("2026-11-20T10:00:00Z"))
        val newer = beforeRestoreFileName(Instant.parse("2026-11-25T08:30:15Z"))
        folder.plant(daily(LocalDate.of(2026, 11, 3)), "x")
        folder.plant(daily(LocalDate.of(2026, 11, 28)), "x")
        folder.plant(SNAPSHOT_BEFORE_RESTORE_FILE, "x")
        folder.plant(older, "x")
        folder.plant(newer, "x")
        folder.plant("history-abc.json", "x")
        folder.plant("notes.txt", "x")

        val result = ListSnapshotsUseCase(folder, backupFolder, dispatcher())() as SnapshotListResult.Loaded

        assertEquals(
            listOf(newer, older, SNAPSHOT_BEFORE_RESTORE_FILE, daily(LocalDate.of(2026, 11, 28)), daily(LocalDate.of(2026, 11, 3))),
            result.snapshots.map { it.fileName },
        )
        assertEquals(Instant.parse("2026-11-25T08:30:15Z"), result.snapshots.first().restoredAt)
        assertNull(result.snapshots[2].restoredAt)
        assertTrue(result.snapshots.take(3).all { it.isBeforeRestore })
        assertFalse(result.snapshots.last().isBeforeRestore)
    }

    @Test
    fun `listing an unreachable folder fails with a message`() = runTest {
        folder.unreachable = true

        val result = ListSnapshotsUseCase(folder, backupFolder, dispatcher())()

        assertTrue(result is SnapshotListResult.Failed)
    }

    // --- reading ---

    @Test
    fun `a snapshot can be read`() = runTest {
        history.items += syncEntry("https://a", syncResult("a", at = 10), id = "x")
        snapshotUseCase()(device)

        val result = ReadSnapshotUseCase(folder, backupFolder, dispatcher())(daily(today))

        assertEquals(1, (result as SnapshotReadResult.Ready).snapshot.entries.size)
    }

    @Test
    fun `a snapshot of a newer version is reported and not read`() = runTest {
        folder.plant("snapshot-2026-11-01.json", """{"app":"utubesummary","format":99,"deviceName":"Tablet"}""")

        val result = ReadSnapshotUseCase(folder, backupFolder, dispatcher())("snapshot-2026-11-01.json")

        assertEquals(SnapshotReadResult.TooNew("Tablet"), result)
    }

    @Test
    fun `a damaged snapshot is invalid and an unreachable folder fails`() = runTest {
        folder.plant("snapshot-2026-11-01.json", "not json")
        val read = ReadSnapshotUseCase(folder, backupFolder, dispatcher())

        assertEquals(SnapshotReadResult.Invalid, read("snapshot-2026-11-01.json"))

        folder.unreachable = true
        assertTrue(read("snapshot-2026-11-01.json") is SnapshotReadResult.Failed)
    }

    // --- the backup folder as a source ---

    @Test
    fun `the backup folder is listed and read apart from the sync folder`() = runTest {
        folder.plant(daily(LocalDate.of(2026, 11, 3)), "sync")
        backupFolder.plant(daily(LocalDate.of(2026, 11, 20)), SyncFileCodec.encode(
            SyncFile(deviceId = "d", deviceName = "Tablet", writtenAt = 1),
        ))

        val listed = ListSnapshotsUseCase(folder, backupFolder, dispatcher())(SnapshotSource.Backup) as SnapshotListResult.Loaded
        val read = ReadSnapshotUseCase(folder, backupFolder, dispatcher())(
            daily(LocalDate.of(2026, 11, 20)), SnapshotSource.Backup,
        )

        assertEquals(listOf(daily(LocalDate.of(2026, 11, 20))), listed.snapshots.map { it.fileName })
        assertEquals(SnapshotSource.Backup, listed.snapshots.single().source)
        assertEquals("Tablet", (read as SnapshotReadResult.Ready).snapshot.deviceName)
    }
}
