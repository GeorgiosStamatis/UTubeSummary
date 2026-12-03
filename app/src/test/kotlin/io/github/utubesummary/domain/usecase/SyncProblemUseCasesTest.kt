package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.sync.SYNC_PROBLEM_AFTER_MILLIS
import io.github.utubesummary.domain.sync.SyncProblem
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.testutil.FakeSyncFolderAccess
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncProblemUseCasesTest {

    private val preferences = FakeUserPreferencesRepository()
    private val access = FakeSyncFolderAccess()
    private val clock = TestClock(now = 5 * SYNC_PROBLEM_AFTER_MILLIS)

    private fun getProblem(scope: TestScope) =
        GetSyncProblemUseCase(preferences, access, clock, UnconfinedTestDispatcher(scope.testScheduler))

    @Test
    fun `a working sync has no problem`() = runTest {
        preferences.prefs.value = UserPreferences(syncEnabled = true, syncFolderUri = "content://f")

        assertNull(getProblem(this)().first())
    }

    @Test
    fun `three failed syncs are a problem with the reason`() = runTest {
        preferences.prefs.value = UserPreferences(
            syncEnabled = true,
            syncFolderUri = "content://f",
            syncFailures = 3,
            syncLastSuccessTime = clock.now - 1_000L,
            syncLastError = "The cloud folder did not answer in time.",
        )

        assertEquals(
            SyncProblem(
                failures = 3,
                lastSuccessTime = clock.now - 1_000L,
                error = "The cloud folder did not answer in time.",
                folderAccessLost = false,
            ),
            getProblem(this)().first(),
        )
    }

    @Test
    fun `a folder whose permission is gone is told apart`() = runTest {
        access.lost += "content://f"
        preferences.prefs.value = UserPreferences(syncEnabled = true, syncFolderUri = "content://f", syncFailures = 3)

        assertEquals(true, getProblem(this)().first()?.folderAccessLost)
    }

    @Test
    fun `dismissing hides the problem and the next failed sync brings it back`() = runTest {
        preferences.prefs.value = UserPreferences(syncEnabled = true, syncFolderUri = "content://f", syncFailures = 3)

        DismissSyncProblemUseCase(preferences)()
        assertNull(getProblem(this)().first())

        preferences.setSyncStatus(clock.now, added = 0, removed = 0, error = "Again")
        assertEquals(4, getProblem(this)().first()?.failures)
    }

    @Test
    fun `a sync that is off has no problem`() = runTest {
        preferences.prefs.value = UserPreferences(syncEnabled = false, syncFailures = 9)

        assertNull(getProblem(this)().first())
    }
}
