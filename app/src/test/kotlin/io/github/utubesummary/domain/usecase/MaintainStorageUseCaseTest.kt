package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.testutil.FakeDatabaseMaintenance
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeImageCacheStorage
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MaintainStorageUseCaseTest {

    private val history = FakeHistoryRepository()
    private val archive = FakeSourceTextArchive()
    private val database = FakeDatabaseMaintenance()
    private val clock = TestClock(now = 200L * 24 * 60 * 60 * 1000)

    private fun TestScope.useCase(): MaintainStorageUseCase {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return MaintainStorageUseCase(history, SweepSavedTextsUseCase(history, archive, dispatcher), database, clock, dispatcher)
    }

    @Test
    fun `deletions older than ninety days are forgotten and newer ones stay`() = runTest {
        val old = HistoryDeletion("link:https://old", "", clock.now - HISTORY_DELETION_RETENTION_MILLIS - 1)
        val recent = HistoryDeletion("link:https://recent", "", clock.now - 1_000L)
        history.deletions += listOf(old, recent)

        useCase()()

        assertEquals(listOf(recent), history.deletions)
    }

    @Test
    fun `saved texts of entries that are gone are deleted and the others stay`() = runTest {
        history.items += syncEntry("https://example.com/kept", syncResult("s", at = 1), id = "kept")
        archive.texts["link:https://example.com/kept"] = "kept text"
        archive.texts["link:https://example.com/gone"] = "orphan"

        useCase()()

        assertEquals(setOf("link:https://example.com/kept"), archive.texts.keys)
    }

    @Test
    fun `the database is compacted at each start`() = runTest {
        useCase()()
        useCase()()

        assertEquals(2, database.compactions)
    }

    @Test
    fun `a failing database does not stop the other steps or throw`() = runTest {
        database.fail = true
        archive.texts["link:https://example.com/gone"] = "orphan"

        useCase()()

        assertTrue(archive.texts.isEmpty())
    }
}
