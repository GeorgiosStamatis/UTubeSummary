package io.github.utubesummary.vm

import io.github.utubesummary.domain.sync.SyncProblem
import io.github.utubesummary.domain.usecase.DismissSyncProblemUseCase
import io.github.utubesummary.domain.usecase.GetSyncProblemUseCase
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.testutil.FakeSyncFolderAccess
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncProblemViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = FakeUserPreferencesRepository()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = SyncProblemViewModel(
        GetSyncProblemUseCase(preferences, FakeSyncFolderAccess(), TestClock(now = 1_000L), dispatcher),
        DismissSyncProblemUseCase(preferences),
    )

    @Test
    fun `the problem is shown and dismissing hides it`() = runTest {
        preferences.prefs.value = UserPreferences(
            syncEnabled = true,
            syncFolderUri = "content://f",
            syncFailures = 3,
            syncLastError = "No network",
        )
        val vm = viewModel()
        val job = vm.problem.launchIn(backgroundScope)
        advanceUntilIdle()

        assertEquals(SyncProblem(3, 0L, "No network", false), vm.problem.value)

        vm.dismiss()
        advanceUntilIdle()

        assertNull(vm.problem.value)
        job.cancel()
    }
}
