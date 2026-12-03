package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.snapshotDate
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.testutil.CountingIdGenerator
import io.github.utubesummary.testutil.FakeDeviceNameProvider
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeSyncFolderAccess
import io.github.utubesummary.testutil.FakeSyncScheduler
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SyncSetupUseCasesTest {

    private val folder = FakeSyncFolder()
    private val preferences = FakeUserPreferencesRepository()
    private val history = FakeHistoryRepository()
    private val access = FakeSyncFolderAccess()
    private val clock = TestClock(now = 9_000L)
    private val treeUri = "content://drive/tree/folder"
    private val scheduler = FakeSyncScheduler()
    private val trigger = SyncTrigger(preferences, scheduler, clock)

    private inner class Setup(scope: TestScope) {
        private val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val check = CheckSyncFolderUseCase(folder, dispatcher)
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
        )
        val enable = EnableSyncUseCase(
            preferences, access, check, syncNow, FakeDeviceNameProvider("Pixel 9"), CountingIdGenerator(), dispatcher,
        )
        val settings = GetSyncSettingsUseCase(preferences, access, dispatcher)
    }

    @Test
    fun `something runs after a successful sync and not after a failed one`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var runs = 0
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
            afterSync = { runs++ },
        )
        preferences.setSyncSetup(enabled = true, folderUri = treeUri, deviceId = "d1", deviceName = "Phone")

        syncNow()
        assertEquals(1, runs)

        folder.unreachable = true
        syncNow()
        assertEquals(1, runs)
    }

    @Test
    fun `a cloud folder that does not answer ends the sync with a message and frees the lock`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
        )
        preferences.setSyncSetup(enabled = true, folderUri = treeUri, deviceId = "d1", deviceName = "Phone")
        folder.onList = { awaitCancellation() }

        val first = syncNow() as SyncNowResult.Done

        assertEquals(SyncOutcome.Failed(SYNC_TIMEOUT_MESSAGE), first.outcome)
        assertEquals(SYNC_TIMEOUT_MESSAGE, preferences.prefs.value.syncLastError)

        folder.onList = null
        assertTrue(syncNow() is SyncNowResult.Done, "the next sync is not blocked")
    }

    @Test
    fun `the settings say when the permission for the folder is gone`() = runTest {
        val setup = Setup(this)
        preferences.setSyncSetup(enabled = true, folderUri = treeUri, deviceId = "d1", deviceName = "Phone")
        preferences.setBackupFolder("content://backup")

        assertFalse(setup.settings().first().folderAccessLost)
        assertFalse(setup.settings().first().backupFolderAccessLost)

        access.lost += treeUri
        access.lost += "content://backup"

        assertTrue(setup.settings().first().folderAccessLost)
        assertTrue(setup.settings().first().backupFolderAccessLost)
    }

    @Test
    fun `without a chosen folder no access is reported lost`() = runTest {
        val settings = Setup(this).settings().first()

        assertFalse(settings.folderAccessLost)
        assertFalse(settings.backupFolderAccessLost)
    }

    // --- the folder check ---

    @Test
    fun `a working folder passes the check and is left clean`() = runTest {
        val result = Setup(this).check()

        assertEquals(SyncFolderCheck.Ok, result)
        assertTrue(folder.files.isEmpty(), "the test file is removed again")
    }

    @Test
    fun `an unreachable folder is reported with its reason`() = runTest {
        folder.unreachable = true

        val result = Setup(this).check()

        assertTrue(result is SyncFolderCheck.Unreachable)
    }

    @Test
    fun `a folder that cannot be written fails the check`() = runTest {
        folder.failWrites = true

        assertEquals(SyncFolderCheck.CannotWrite, Setup(this).check())
    }

    @Test
    fun `a folder that does not list new files fails the check`() = runTest {
        folder.hideListing = true

        assertEquals(SyncFolderCheck.CannotList, Setup(this).check())
    }

    @Test
    fun `a folder that reads back something else fails the check`() = runTest {
        folder.corruptReads = true

        assertEquals(SyncFolderCheck.CannotReadBack, Setup(this).check())
    }

    // --- turning sync on ---

    @Test
    fun `turning sync on stores the setup and runs the first sync`() = runTest {
        history.items += syncEntry("https://example.com/a", syncResult("mine", at = 10), id = "x")
        val setup = Setup(this)

        val result = setup.enable(treeUri, "  Kitchen tablet ")

        assertEquals(EnableSyncResult.Enabled(SyncOutcome.Synced(added = 0, removed = 0)), result)
        val prefs = preferences.prefs.value
        assertTrue(prefs.syncEnabled)
        assertEquals(treeUri, prefs.syncFolderUri)
        assertEquals("Kitchen tablet", prefs.syncDeviceName)
        assertEquals(12, prefs.syncDeviceId.length)
        assertFalse(prefs.syncDeviceId.contains("-"))
        assertEquals(listOf(treeUri), access.granted)
        assertEquals(9_000L, prefs.syncLastTime)
        assertEquals("", prefs.syncLastError)
        assertTrue(syncFileName(prefs.syncDeviceId) in folder.files)
    }

    @Test
    fun `a blank name gets the phone model`() = runTest {
        Setup(this).enable(treeUri, "   ")

        assertEquals("Pixel 9", preferences.prefs.value.syncDeviceName)
    }

    @Test
    fun `the first sync brings in what the folder already holds`() = runTest {
        val other = FakeHistoryRepository().apply {
            items += syncEntry("https://example.com/b", syncResult("theirs", at = 5), id = "t1")
        }
        val otherDispatcher = UnconfinedTestDispatcher(testScheduler)
        SyncHistoryUseCase(other, FakeUserPreferencesRepository(), folder, clock, otherDispatcher)(SyncDevice("tablet", "Tablet"))

        val result = Setup(this).enable(treeUri, "Phone")

        assertEquals(EnableSyncResult.Enabled(SyncOutcome.Synced(added = 1, removed = 0)), result)
        assertEquals(1, history.items.size)
        assertEquals(1, preferences.prefs.value.syncLastAdded)
    }

    @Test
    fun `a folder that fails the check leaves sync off and the settings unchanged`() = runTest {
        folder.hideListing = true

        val result = Setup(this).enable(treeUri, "Phone")

        assertEquals(EnableSyncResult.FolderRejected(SyncFolderCheck.CannotList), result)
        val prefs = preferences.prefs.value
        assertFalse(prefs.syncEnabled)
        assertEquals("", prefs.syncFolderUri)
        assertEquals("", prefs.syncDeviceId)
    }

    @Test
    fun `a rejected new folder keeps the old working one`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        val before = preferences.prefs.value
        folder.failWrites = true

        val result = setup.enable("content://other/tree/x", "Phone")

        assertTrue(result is EnableSyncResult.FolderRejected)
        assertEquals(before, preferences.prefs.value)
    }

    @Test
    fun `choosing another folder keeps the device id`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        val id = preferences.prefs.value.syncDeviceId

        setup.enable("content://other/tree/x", "Phone")

        assertEquals(id, preferences.prefs.value.syncDeviceId)
        assertEquals("content://other/tree/x", preferences.prefs.value.syncFolderUri)
    }

    @Test
    fun `a folder permission that cannot be kept is reported as unreachable`() = runTest {
        access.failGrant = true

        val result = Setup(this).enable(treeUri, "Phone")

        assertTrue((result as EnableSyncResult.FolderRejected).check is SyncFolderCheck.Unreachable)
        assertFalse(preferences.prefs.value.syncEnabled)
    }

    // --- Sync now ---

    @Test
    fun `sync now does nothing while sync is off`() = runTest {
        assertEquals(SyncNowResult.NotEnabled, Setup(this).syncNow())
        assertTrue(folder.writes.isEmpty())
    }

    @Test
    fun `sync now stores the time and the counts`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        clock.now = 20_000L

        val result = setup.syncNow()

        assertEquals(SyncNowResult.Done(SyncOutcome.Synced(added = 0, removed = 0)), result)
        assertEquals(20_000L, preferences.prefs.value.syncLastTime)
        assertEquals("", preferences.prefs.value.syncLastError)
    }

    @Test
    fun `a successful sync also writes the snapshot of the day`() = runTest {
        history.items += syncEntry("https://example.com/a", syncResult("mine", at = 10), id = "x")

        Setup(this).enable(treeUri, "Phone")

        // The test clock stands at 9 seconds after 1970.
        assertTrue(snapshotFileName(LocalDate.of(1970, 1, 1)) in folder.files)
    }

    @Test
    fun `a failed sync writes no snapshot`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        folder.files.keys.filter { snapshotDate(it) != null }.forEach { folder.files.remove(it) }
        folder.unreachable = true

        setup.syncNow()
        folder.unreachable = false

        assertTrue(folder.files.keys.none { snapshotDate(it) != null })
    }

    @Test
    fun `a failed sync stores the reason and keeps sync on`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        folder.unreachable = true
        clock.now = 30_000L

        val result = setup.syncNow() as SyncNowResult.Done

        assertTrue(result.outcome is SyncOutcome.Failed)
        val prefs = preferences.prefs.value
        assertTrue(prefs.syncEnabled)
        assertEquals(30_000L, prefs.syncLastTime)
        assertTrue(prefs.syncLastError.isNotBlank())
    }

    @Test
    fun `failed syncs are counted and a successful one starts the count again`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        assertEquals(0, preferences.prefs.value.syncFailures)
        val lastSuccess = clock.now
        folder.unreachable = true

        clock.now += 1_000L
        setup.syncNow()
        clock.now += 1_000L
        setup.syncNow()

        assertEquals(2, preferences.prefs.value.syncFailures)
        assertEquals(lastSuccess, preferences.prefs.value.syncLastSuccessTime)

        folder.unreachable = false
        clock.now += 1_000L
        setup.syncNow()

        assertEquals(0, preferences.prefs.value.syncFailures)
        assertEquals(clock.now, preferences.prefs.value.syncLastSuccessTime)
    }

    @Test
    fun `a second sync now while one is running is ignored`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        val release = CompletableDeferred<Unit>()
        folder.onList = { release.await() }

        val first = launch(UnconfinedTestDispatcher(testScheduler)) { setup.syncNow() }
        runCurrent()
        val second = setup.syncNow()
        release.complete(Unit)
        first.join()

        assertEquals(SyncNowResult.AlreadyRunning, second)
    }

    // --- the other settings ---

    @Test
    fun `renaming a device stores the trimmed name and ignores a blank one`() = runTest {
        val rename = RenameSyncDeviceUseCase(preferences)

        rename("  Phone upstairs ")
        rename("   ")

        assertEquals("Phone upstairs", preferences.prefs.value.syncDeviceName)
    }

    @Test
    fun `turning sync off keeps the folder, the device and the history`() = runTest {
        val setup = Setup(this)
        history.items += syncEntry("https://example.com/a", syncResult("mine", at = 10), id = "x")
        setup.enable(treeUri, "Phone")
        val id = preferences.prefs.value.syncDeviceId

        DisableSyncUseCase(preferences, trigger)()

        val prefs = preferences.prefs.value
        assertFalse(prefs.syncEnabled)
        assertEquals(treeUri, prefs.syncFolderUri)
        assertEquals(id, prefs.syncDeviceId)
        assertEquals(1, history.items.size)
        assertEquals(SyncNowResult.NotEnabled, setup.syncNow())
    }

    @Test
    fun `turning sync off drops the waiting background sync`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        trigger.onHistoryChanged()
        assertTrue(scheduler.waiting != null)

        DisableSyncUseCase(preferences, trigger)()

        assertEquals(null, scheduler.waiting)
    }

    @Test
    fun `the wi-fi switch is stored and moves the waiting sync to the new network rule`() = runTest {
        val setup = Setup(this)
        setup.enable(treeUri, "Phone")
        trigger.onHistoryChanged()

        SetSyncWifiOnlyUseCase(preferences, trigger)(true)

        assertTrue(preferences.prefs.value.syncWifiOnly)
        assertEquals(true, scheduler.waiting?.wifiOnly)
        assertTrue(setup.settings().first().wifiOnly)
    }

    @Test
    fun `the settings show the folder by its name`() = runTest {
        val setup = Setup(this)
        access.names[treeUri] = "Summaries"
        setup.enable(treeUri, "Phone")

        val shown = setup.settings().first()

        assertTrue(shown.enabled)
        assertEquals("Summaries", shown.folderName)
        assertEquals("Phone", shown.deviceName)
        assertEquals(9_000L, shown.lastTime)
    }
}
