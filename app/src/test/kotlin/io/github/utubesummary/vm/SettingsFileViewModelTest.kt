package io.github.utubesummary.vm

import io.github.utubesummary.domain.provider.NoLlmDebugLog
import io.github.utubesummary.domain.provider.TextFileWriter
import io.github.utubesummary.domain.usecase.ApplySettingsImportUseCase
import io.github.utubesummary.domain.usecase.ClearLlmDebugLogUseCase
import io.github.utubesummary.domain.usecase.SaveLlmDebugLogUseCase
import io.github.utubesummary.domain.usecase.ExportSettingsUseCase
import io.github.utubesummary.domain.usecase.ReadSettingsFileUseCase
import io.github.utubesummary.domain.usecase.SettingsImportOutcome
import io.github.utubesummary.domain.usecase.SettingsReadFailure
import io.github.utubesummary.domain.usecase.SettingsReadResult
import io.github.utubesummary.model.SettingsFile
import io.github.utubesummary.model.SettingsImportDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsFileViewModelTest {

    private var exportResult: Result<Unit> = Result.success(Unit)
    private var readResult: SettingsReadResult = SettingsReadResult.Ready(
        SettingsFile(theme = 1),
        SettingsImportDescription(providers = 0, models = 0, hasPrompts = false, profiles = 0, hasOptions = true),
    )
    private var applyResult: Result<SettingsImportOutcome> = Result.success(SettingsImportOutcome(providersWithoutKey = 2))
    private var applied: SettingsFile? = null

    private val viewModel
        get() = SettingsFileViewModel(
            exportSettings = object : ExportSettingsUseCase {
                override suspend fun invoke(uri: String) = exportResult
            },
            readSettingsFile = object : ReadSettingsFileUseCase {
                override suspend fun invoke(uri: String) = readResult
            },
            applySettingsImport = object : ApplySettingsImportUseCase {
                override suspend fun invoke(file: SettingsFile): Result<SettingsImportOutcome> {
                    applied = file
                    return applyResult
                }
            },
            saveDebugLog = SaveLlmDebugLogUseCase(NoLlmDebugLog, object : TextFileWriter {
                override suspend fun writeText(uriString: String, text: String) = Unit
            }),
            clearDebugLog = ClearLlmDebugLogUseCase(NoLlmDebugLog),
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a valid file waits for the confirmation and changes nothing`() = runTest {
        val vm = viewModel

        vm.read("content://file")

        assertTrue(vm.state.value is SettingsFileState.Confirm)
        assertEquals(null, applied)
    }

    @Test
    fun `confirming applies the file and reports the providers that need a key`() = runTest {
        val vm = viewModel
        vm.read("content://file")

        vm.confirm()

        assertEquals(SettingsFile(theme = 1), applied)
        assertEquals(SettingsFileState.Done(providersWithoutKey = 2), vm.state.value)
    }

    @Test
    fun `confirming without a file does nothing`() = runTest {
        val vm = viewModel

        vm.confirm()

        assertEquals(SettingsFileState.Idle, vm.state.value)
        assertEquals(null, applied)
    }

    @Test
    fun `cancelling the confirmation leaves the settings alone`() = runTest {
        val vm = viewModel
        vm.read("content://file")

        vm.clear()

        assertEquals(SettingsFileState.Idle, vm.state.value)
        assertEquals(null, applied)
    }

    @Test
    fun `a bad file is reported with its reason`() = runTest {
        readResult = SettingsReadResult.Failed(SettingsReadFailure.TOO_NEW)
        val vm = viewModel

        vm.read("content://file")

        assertEquals(SettingsFileState.Failed(SettingsFileFailure.TOO_NEW), vm.state.value)
    }

    @Test
    fun `a failing apply is reported`() = runTest {
        applyResult = Result.failure(IllegalStateException("boom"))
        val vm = viewModel
        vm.read("content://file")

        vm.confirm()

        assertEquals(SettingsFileState.Failed(SettingsFileFailure.APPLY_FAILED), vm.state.value)
    }
}
