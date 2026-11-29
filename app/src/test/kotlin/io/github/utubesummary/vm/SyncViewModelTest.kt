package io.github.utubesummary.vm

import io.github.utubesummary.domain.usecase.BackupHistoryUseCase
import io.github.utubesummary.domain.usecase.CheckSyncFolderUseCase
import io.github.utubesummary.domain.usecase.DisableSyncUseCase
import io.github.utubesummary.domain.usecase.EnableSyncUseCase
import io.github.utubesummary.domain.usecase.GetSyncSettingsUseCase
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.domain.usecase.RemoveBackupFolderUseCase
import io.github.utubesummary.domain.usecase.RenameSyncDeviceUseCase
import io.github.utubesummary.domain.usecase.SetBackupFolderUseCase
import io.github.utubesummary.domain.usecase.SetSyncWifiOnlyUseCase
import io.github.utubesummary.domain.usecase.SnapshotHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncNowUseCase
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.testutil.CountingIdGenerator
import io.github.utubesummary.testutil.FakeDeviceNameProvider
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeSyncFolderAccess
import io.github.utubesummary.testutil.FakeSyncScheduler
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {

    private val folder = FakeSyncFolder()
    private val backupFolder = FakeSyncFolder()
    private val preferences = FakeUserPreferencesRepository()
    private val access = FakeSyncFolderAccess()
    private val clock = TestClock(now = 5_000L)
    private val scheduler = FakeSyncScheduler()
    private val trigger = SyncTrigger(preferences, scheduler, clock)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(scope: TestScope): SyncViewModel {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val history = FakeHistoryRepository()
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            BackupHistoryUseCase(history, backupFolder, preferences, clock, dispatcher),
            clock,
        )
        return SyncViewModel(
            getSyncSettings = GetSyncSettingsUseCase(preferences, access, dispatcher),
            enableSync = EnableSyncUseCase(
                preferences, access, CheckSyncFolderUseCase(folder, dispatcher), syncNow,
                FakeDeviceNameProvider(), CountingIdGenerator(), dispatcher,
            ),
            syncNow = syncNow,
            renameDevice = RenameSyncDeviceUseCase(preferences),
            disableSync = DisableSyncUseCase(preferences, trigger),
            setWifiOnly = SetSyncWifiOnlyUseCase(preferences, trigger),
            setBackupFolder = SetBackupFolderUseCase(
                preferences, access, CheckSyncFolderUseCase(folder, dispatcher), backupFolder,
                BackupHistoryUseCase(history, backupFolder, preferences, clock, dispatcher), dispatcher,
            ),
            removeBackupFolder = RemoveBackupFolderUseCase(preferences),
        )
    }

    private fun TestScope.collect(viewModel: SyncViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun `sync starts off and idle`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertFalse(state.settings.enabled)
        assertFalse(state.working)
        assertNull(state.result)
    }

    @Test
    fun `choosing a working folder turns sync on and shows the first result`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        access.names["content://tree"] = "Summaries"

        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.settings.enabled)
        assertEquals("Summaries", state.settings.folderName)
        assertEquals("Phone", state.settings.deviceName)
        assertEquals(SyncResultView.Synced(added = 0, removed = 0, notices = emptyList()), state.result)
        assertFalse(state.working)
    }

    @Test
    fun `a folder that fails the check keeps sync off and says why`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        folder.failWrites = true

        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.settings.enabled)
        assertEquals(SyncResultView.FolderRejected(SyncFolderCheck.CannotWrite), state.result)
        assertFalse(state.working)
    }

    @Test
    fun `sync now shows its result and a new action clears the old one`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()
        viewModel.onResultShown()
        assertNull(viewModel.uiState.value.result)

        folder.unreachable = true
        viewModel.onSyncNow()
        advanceUntilIdle()

        val failed = viewModel.uiState.value.result
        assertTrue(failed is SyncResultView.Failed)
        assertTrue(viewModel.uiState.value.settings.lastError.isNotBlank())
    }

    @Test
    fun `the wi-fi switch is stored and shown`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.wifiOnly)

        viewModel.onWifiOnlyChanged(true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.settings.wifiOnly)
    }

    @Test
    fun `renaming and turning off change the settings`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()

        viewModel.onRename("Kitchen tablet")
        advanceUntilIdle()
        assertEquals("Kitchen tablet", viewModel.uiState.value.settings.deviceName)

        viewModel.onTurnOff()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.enabled)
        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun `choosing a backup folder shows it, choosing the sync folder is refused, stopping removes it`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onFolderChosen("content://tree", "Phone")
        advanceUntilIdle()
        viewModel.onResultShown()

        viewModel.onBackupFolderChosen("content://tree")
        advanceUntilIdle()
        assertEquals(SyncResultView.BackupSameFolder, viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.settings.backupEnabled)

        viewModel.onBackupFolderChosen("content://backup")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.settings.backupEnabled)
        assertTrue(backupFolder.files.keys.any { it.startsWith("snapshot-") })

        viewModel.onBackupRemoved()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.settings.backupEnabled)
    }

    @Test
    fun `a backup folder that fails the check is not kept`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        backupFolder.failWrites = true

        viewModel.onBackupFolderChosen("content://backup")
        advanceUntilIdle()

        assertEquals(SyncResultView.BackupFolderRejected(SyncFolderCheck.CannotWrite), viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.settings.backupEnabled)
    }
}
