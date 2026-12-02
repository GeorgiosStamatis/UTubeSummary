package io.github.utubesummary.vm

import io.github.utubesummary.domain.usecase.ClearSavedTextsUseCase
import io.github.utubesummary.domain.usecase.ExportSavedTextsUseCase
import io.github.utubesummary.domain.usecase.GetKeepSourceTextUseCase
import io.github.utubesummary.domain.usecase.GetSavedTextsUsageUseCase
import io.github.utubesummary.domain.usecase.SetKeepSourceTextUseCase
import io.github.utubesummary.testutil.FakeBinaryFileWriter
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedTextsViewModelTest {

    private val preferences = FakeUserPreferencesRepository()
    private val archive = FakeSourceTextArchive()
    private val history = FakeHistoryRepository()
    private val writer = FakeBinaryFileWriter()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(scope: TestScope): SavedTextsViewModel {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        return SavedTextsViewModel(
            getKeepSourceText = GetKeepSourceTextUseCase(preferences),
            setKeepSourceText = SetKeepSourceTextUseCase(preferences),
            getUsage = GetSavedTextsUsageUseCase(archive, dispatcher),
            clearTexts = ClearSavedTextsUseCase(archive, dispatcher),
            exportTexts = ExportSavedTextsUseCase(history, archive, writer, dispatcher),
        )
    }

    private fun TestScope.collect(viewModel: SavedTextsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun `the screen shows the switch and how much is saved`() = runTest {
        archive.texts["a"] = "12345"
        archive.texts["b"] = "123"

        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.keep)
        assertEquals(2, state.usage.count)
        assertEquals(8L, state.usage.bytes)
    }

    @Test
    fun `the switch is stored`() = runTest {
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        viewModel.onKeepChanged(false)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.keep)
        assertFalse(preferences.prefs.value.keepSourceText)
    }

    @Test
    fun `clearing deletes every saved text and says so once`() = runTest {
        archive.texts["a"] = "text"
        val viewModel = viewModel(this).also { collect(it) }
        advanceUntilIdle()

        viewModel.onClear()
        advanceUntilIdle()

        assertTrue(archive.texts.isEmpty())
        assertEquals(0, viewModel.uiState.value.usage.count)
        assertTrue(viewModel.uiState.value.cleared)

        viewModel.onClearedShown()
        assertFalse(viewModel.uiState.value.cleared)
    }
}
