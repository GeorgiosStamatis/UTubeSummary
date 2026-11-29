package io.github.utubesummary.vm

import io.github.utubesummary.domain.usecase.BackupHistoryUseCase
import io.github.utubesummary.domain.usecase.ForgetSyncDeviceUseCase
import io.github.utubesummary.domain.usecase.ListSyncDevicesUseCase
import io.github.utubesummary.domain.usecase.SnapshotHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncNowUseCase
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModelTest {

    private val folder = FakeSyncFolder()
    private val history = FakeHistoryRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val clock = TestClock(now = 5_000L)
    private val tabletFile = syncFileName("tablet")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(scope: TestScope): DevicesViewModel {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
        )
        return DevicesViewModel(
            listDevices = ListSyncDevicesUseCase(folder, preferences, dispatcher),
            forgetDevice = ForgetSyncDeviceUseCase(history, folder, preferences, syncNow, dispatcher),
        )
    }

    private fun TestScope.collect(viewModel: DevicesViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private suspend fun turnSyncOn() {
        preferences.setSyncSetup(enabled = true, folderUri = "content://tree", deviceId = "phone", deviceName = "Phone")
    }

    private fun plantTablet() {
        folder.plant(
            tabletFile,
            """{"app":"utubesummary","format":1,"deviceId":"tablet","deviceName":"Tablet","writtenAt":1000,"entries":[]}""",
        )
    }

    @Test
    fun `the screen lists the other devices`() = runTest {
        plantTablet()

        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loading)
        assertEquals(listOf("Tablet"), state.devices.map { it.deviceName })
        assertNull(state.error)
    }

    @Test
    fun `an unreachable folder shows the reason`() = runTest {
        folder.unreachable = true

        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.error)
    }

    @Test
    fun `asking to forget waits for the confirmation and cancelling changes nothing`() = runTest {
        turnSyncOn()
        plantTablet()
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        viewModel.onForgetRequested(viewModel.uiState.value.devices.single())
        assertEquals(tabletFile, viewModel.uiState.value.pending?.fileName)
        viewModel.onForgetCancelled()

        assertNull(viewModel.uiState.value.pending)
        assertTrue(tabletFile in folder.files)
    }

    @Test
    fun `confirming deletes the file and reloads the list`() = runTest {
        turnSyncOn()
        plantTablet()
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onForgetRequested(viewModel.uiState.value.devices.single())

        viewModel.onForgetConfirmed()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(tabletFile in folder.files)
        assertEquals(DevicesResultView.Forgotten(syncFailure = null), state.result)
        assertTrue(state.devices.isEmpty())
        assertFalse(state.working)
    }

    @Test
    fun `forgetting with sync off says so and deletes nothing`() = runTest {
        plantTablet()
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onForgetRequested(viewModel.uiState.value.devices.single())

        viewModel.onForgetConfirmed()
        advanceUntilIdle()

        assertEquals(DevicesResultView.SyncOff, viewModel.uiState.value.result)
        assertTrue(tabletFile in folder.files)
    }
}
