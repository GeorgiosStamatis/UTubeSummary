package io.github.utubesummary.vm

import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.usecase.ListSnapshotsUseCase
import io.github.utubesummary.domain.usecase.ReadSnapshotUseCase
import io.github.utubesummary.domain.usecase.RestoreSnapshotUseCase
import io.github.utubesummary.domain.usecase.SnapshotHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncHistoryUseCase
import io.github.utubesummary.domain.usecase.SyncNowUseCase
import io.github.utubesummary.model.SNAPSHOT_BEFORE_RESTORE_FILE
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.model.toSyncEntry
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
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
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotsViewModelTest {

    private val folder = FakeSyncFolder()
    private val history = FakeHistoryRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val clock = TestClock(now = 5_000L)
    private val oldDay = snapshotFileName(LocalDate.of(2026, 11, 1))
    private val newDay = snapshotFileName(LocalDate.of(2026, 11, 20))

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(scope: TestScope): SnapshotsViewModel {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher),
            clock,
        )
        return SnapshotsViewModel(
            listSnapshots = ListSnapshotsUseCase(folder, dispatcher),
            readSnapshot = ReadSnapshotUseCase(folder, dispatcher),
            restoreSnapshot = RestoreSnapshotUseCase(history, folder, preferences, syncNow, clock, dispatcher),
        )
    }

    private fun TestScope.collect(viewModel: SnapshotsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun plantSnapshot(name: String, vararg links: String) {
        val entries = links.mapIndexed { index, link ->
            syncEntry(link, syncResult("text of $link", at = 100L + index), id = "snap-$index").toSyncEntry()
        }
        folder.plant(name, SyncFileCodec.encode(SyncFile(deviceId = "t1", deviceName = "Tablet", writtenAt = 1, entries = entries)))
    }

    private suspend fun turnSyncOn() {
        preferences.setSyncSetup(enabled = true, folderUri = "content://tree", deviceId = "p1", deviceName = "Phone")
    }

    @Test
    fun `the screen lists the snapshots of the folder`() = runTest {
        plantSnapshot(oldDay, "https://a")
        plantSnapshot(newDay, "https://a", "https://b")

        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loading)
        assertEquals(listOf(newDay, oldDay), state.snapshots.map { it.fileName })
        assertNull(state.error)
    }

    @Test
    fun `a folder without snapshots shows an empty list`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.snapshots.isEmpty())
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `an unreachable folder shows the reason`() = runTest {
        folder.unreachable = true

        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertNotNull(viewModel.uiState.value.error)
    }

    @Test
    fun `choosing a snapshot asks for the confirmation with its numbers`() = runTest {
        plantSnapshot(newDay, "https://a", "https://b")
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        viewModel.onSnapshotChosen(viewModel.uiState.value.snapshots.first())
        advanceUntilIdle()

        val pending = viewModel.uiState.value.pending
        assertEquals(2, pending?.entryCount)
        assertEquals("Tablet", pending?.deviceName)
        assertFalse(viewModel.uiState.value.working)
    }

    @Test
    fun `cancelling the confirmation changes nothing`() = runTest {
        plantSnapshot(newDay, "https://a")
        history.items += syncEntry("https://mine", syncResult("mine", at = 50), id = "mine")
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onSnapshotChosen(viewModel.uiState.value.snapshots.first())
        advanceUntilIdle()

        viewModel.onRestoreCancelled()

        assertNull(viewModel.uiState.value.pending)
        assertEquals(listOf("https://mine"), history.items.map { it.sourceLink })
    }

    @Test
    fun `a snapshot of a newer version is not offered for restore`() = runTest {
        folder.plant(newDay, """{"app":"utubesummary","format":99,"deviceName":"Tablet"}""")
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        viewModel.onSnapshotChosen(viewModel.uiState.value.snapshots.first())
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pending)
        assertEquals(SnapshotsResultView.TooNew, viewModel.uiState.value.result)
    }

    @Test
    fun `confirming replaces the History, reports it and lists the copy before the restore`() = runTest {
        turnSyncOn()
        plantSnapshot(newDay, "https://a", "https://b")
        history.items += syncEntry("https://mine", syncResult("mine", at = 50), id = "mine")
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onSnapshotChosen(viewModel.uiState.value.snapshots.first())
        advanceUntilIdle()

        viewModel.onRestoreConfirmed()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(setOf("https://a", "https://b"), history.items.mapNotNull { it.sourceLink }.toSet())
        assertEquals(SnapshotsResultView.Restored(entries = 2, syncFailure = null), state.result)
        assertNull(state.pending)
        assertFalse(state.working)
        assertEquals(SNAPSHOT_BEFORE_RESTORE_FILE, state.snapshots.first().fileName)
    }

    @Test
    fun `a restore with sync off says so and changes nothing`() = runTest {
        plantSnapshot(newDay, "https://a")
        history.items += syncEntry("https://mine", syncResult("mine", at = 50), id = "mine")
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()
        viewModel.onSnapshotChosen(viewModel.uiState.value.snapshots.first())
        advanceUntilIdle()

        viewModel.onRestoreConfirmed()
        advanceUntilIdle()

        assertEquals(SnapshotsResultView.SyncOff, viewModel.uiState.value.result)
        assertEquals(listOf("https://mine"), history.items.map { it.sourceLink })
    }
}
