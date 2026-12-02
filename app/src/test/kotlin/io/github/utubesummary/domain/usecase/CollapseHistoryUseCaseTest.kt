package io.github.utubesummary.domain.usecase

import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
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
class CollapseHistoryUseCaseTest {

    private val history = FakeHistoryRepository()
    private val preferences = FakeUserPreferencesRepository()

    private fun TestScope.useCase() =
        CollapseHistoryUseCase(history, preferences, UnconfinedTestDispatcher(testScheduler))

    private val watch = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val shared = "https://youtube.com/watch?v=dQw4w9WgXcQ&is=abc123"

    @Test
    fun `entries of one video are joined and keep the newest summary`() = runTest {
        history.items += syncEntry(watch, syncResult("imported", at = 0), id = "imported")
        history.items += syncEntry(shared, syncResult("real", at = 500, profile = "quick_brief"), id = "real")

        useCase()()

        assertEquals(1, history.items.size)
        assertEquals(listOf("real"), history.items.single().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `an entry with several summaries is cut to the newest one and keeps its pin`() = runTest {
        history.items += syncEntry(
            "https://example.com/a",
            syncResult("first", at = 10),
            syncResult("second", at = 20, profile = "quick_brief"),
            id = "x",
            pinned = true,
            pinnedAt = 5,
        )

        useCase()()

        val entry = history.items.single()
        assertEquals(listOf("second"), entry.allResultsOldestFirst().map { it.summary })
        assertTrue(entry.pinned)
        assertEquals("x", entry.id)
    }

    @Test
    fun `no deletion is remembered, so the other devices are not told anything`() = runTest {
        history.items += syncEntry(watch, syncResult("imported", at = 0), id = "imported")
        history.items += syncEntry(shared, syncResult("real", at = 500), id = "real")

        useCase()()

        assertTrue(history.deletions.isEmpty())
        assertTrue(history.deleted.isEmpty())
    }

    @Test
    fun `it runs once`() = runTest {
        history.items += syncEntry("https://example.com/a", syncResult("one", at = 10), id = "x")
        useCase()()
        assertTrue(preferences.prefs.value.historyLatestOnly)

        // An old entry that appears afterwards (for example from a file of an old version) is not touched here.
        history.items += syncEntry(
            "https://example.com/b",
            syncResult("first", at = 10),
            syncResult("second", at = 20, profile = "quick_brief"),
            id = "y",
        )
        useCase()()

        assertEquals(2, history.items.single { it.id == "y" }.allResultsOldestFirst().size)
    }

    @Test
    fun `an empty History is fine and the flag is set`() = runTest {
        useCase()()

        assertTrue(history.items.isEmpty())
        assertTrue(preferences.prefs.value.historyLatestOnly)
    }
}
