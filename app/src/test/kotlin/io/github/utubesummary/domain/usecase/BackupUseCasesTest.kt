package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeSyncFolderAccess
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class BackupUseCasesTest {

    private val folder = FakeSyncFolder()
    private val backupFolder = FakeSyncFolder()
    private val history = FakeHistoryRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val access = FakeSyncFolderAccess()
    private val today = LocalDate.of(2026, 11, 29)
    private val clock = TestClock(now = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 3_600_000L)
    private val device = SyncDevice("d1", "Phone")
    private val syncUri = "content://sync"
    private val backupUri = "content://backup"

    private fun TestScope.dispatcher() = UnconfinedTestDispatcher(testScheduler)

    private fun TestScope.backupUseCase() = BackupHistoryUseCase(history, backupFolder, preferences, clock, dispatcher())

    private fun TestScope.setBackupUseCase() = SetBackupFolderUseCase(
        preferences, access, CheckSyncFolderUseCase(folder, dispatcher()), backupFolder, backupUseCase(), dispatcher(),
    )

    private fun TestScope.syncNowUseCase() = SyncNowUseCase(
        preferences,
        SyncHistoryUseCase(history, preferences, folder, clock, dispatcher()),
        SnapshotHistoryUseCase(history, folder, clock, dispatcher()),
        backupUseCase(),
        clock,
    )

    private suspend fun turnSyncOn() {
        preferences.setSyncSetup(enabled = true, folderUri = syncUri, deviceId = "d1", deviceName = "Phone")
    }

    private fun backupFiles() = backupFolder.files.keys.toList()

    // --- the daily backup ---

    @Test
    fun `nothing is written when no backup folder is set`() = runTest {
        backupUseCase()(device)

        assertTrue(backupFolder.writes.isEmpty())
    }

    @Test
    fun `the backup folder gets the snapshot of the day and only that`() = runTest {
        preferences.setBackupFolder(backupUri)
        history.items += syncEntry("https://a", syncResult("a", at = 10), id = "x")

        backupUseCase()(device)

        assertEquals(listOf(snapshotFileName(today)), backupFiles())
        assertEquals(clock.now, preferences.prefs.value.syncBackupLastTime)
        assertEquals("", preferences.prefs.value.syncBackupLastError)
    }

    @Test
    fun `there is one backup a day and old ones are deleted by the same retention`() = runTest {
        preferences.setBackupFolder(backupUri)
        (11..19).forEach { backupFolder.plant(snapshotFileName(LocalDate.of(2026, 11, it)), "old") }
        val useCase = backupUseCase()

        useCase(device)
        useCase(device)

        assertEquals(1, backupFolder.writes.count { it == snapshotFileName(today) })
        val expected = (listOf(29) + (14..19).toList()).map { snapshotFileName(LocalDate.of(2026, 11, it)) }
        assertEquals(expected.toSet(), backupFiles().toSet())
    }

    @Test
    fun `a failing backup is recorded and does not throw`() = runTest {
        preferences.setBackupFolder(backupUri)
        backupFolder.failWrites = true

        backupUseCase()(device)

        assertTrue(preferences.prefs.value.syncBackupLastError.isNotBlank())
        assertEquals(clock.now, preferences.prefs.value.syncBackupLastTime)
    }

    @Test
    fun `a sync also backs up and a failing backup does not fail the sync`() = runTest {
        turnSyncOn()
        preferences.setBackupFolder(backupUri)
        val syncNow = syncNowUseCase()

        val first = syncNow() as SyncNowResult.Done
        assertTrue(first.outcome is SyncOutcome.Synced)
        assertTrue(snapshotFileName(today) in backupFolder.files)

        backupFolder.files.clear()
        backupFolder.failWrites = true
        val second = syncNow() as SyncNowResult.Done
        assertTrue(second.outcome is SyncOutcome.Synced)
        assertTrue(preferences.prefs.value.syncBackupLastError.isNotBlank())
        assertEquals("", preferences.prefs.value.syncLastError)
    }

    // --- choosing the folder ---

    @Test
    fun `a working folder is stored and the first backup is made at once`() = runTest {
        turnSyncOn()

        val result = setBackupUseCase()(backupUri)

        assertEquals(SetBackupResult.Enabled, result)
        assertEquals(backupUri, preferences.prefs.value.syncBackupFolderUri)
        assertEquals(listOf(backupUri), access.granted)
        assertTrue(snapshotFileName(today) in backupFolder.files)
        assertFalse("utubesummary-check.txt" in backupFolder.files, "the test file is removed again")
    }

    @Test
    fun `the sync folder cannot be the backup folder`() = runTest {
        turnSyncOn()

        val result = setBackupUseCase()(syncUri)

        assertEquals(SetBackupResult.SameAsSyncFolder, result)
        assertEquals("", preferences.prefs.value.syncBackupFolderUri)
    }

    @Test
    fun `a folder that fails the check keeps the old setting`() = runTest {
        turnSyncOn()
        setBackupUseCase()(backupUri)
        backupFolder.failWrites = true

        val result = setBackupUseCase()("content://other")

        assertEquals(SetBackupResult.FolderRejected(SyncFolderCheck.CannotWrite), result)
        assertEquals(backupUri, preferences.prefs.value.syncBackupFolderUri)
    }

    @Test
    fun `a folder permission that cannot be kept is reported as unreachable`() = runTest {
        access.failGrant = true

        val result = setBackupUseCase()(backupUri)

        assertTrue((result as SetBackupResult.FolderRejected).check is SyncFolderCheck.Unreachable)
        assertEquals("", preferences.prefs.value.syncBackupFolderUri)
    }

    @Test
    fun `stopping the backup clears the folder and its status and keeps the files`() = runTest {
        turnSyncOn()
        setBackupUseCase()(backupUri)

        RemoveBackupFolderUseCase(preferences)()

        assertEquals("", preferences.prefs.value.syncBackupFolderUri)
        assertEquals(0L, preferences.prefs.value.syncBackupLastTime)
        assertTrue(snapshotFileName(today) in backupFolder.files)
    }
}
