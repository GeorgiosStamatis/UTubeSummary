package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IdGenerator
import io.github.utubesummary.model.CRITICAL_ANALYST_PROFILE_ID
import io.github.utubesummary.llm.builtInProfilePrompts
import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.testutil.CountingSyncChangeListener
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpdateSummaryProfilesUseCaseTest {

    private val repository = FakeUserPreferencesRepository()
    private val useCase = UpdateSummaryProfilesUseCase(repository)

    private fun profiles() = resolveProfiles(repository.prefs.value)

    @Test
    fun `a new profile gets the next generated id`() = runTest {
        val generated = ArrayDeque(listOf("id-1", "id-2"))
        val fixedIds = UpdateSummaryProfilesUseCase(repository, object : IdGenerator {
            override fun newId(): String = generated.removeFirst()
        })

        assertEquals("id-1", fixedIds.save(null, "First", "prompt one", structuredOutput = false))
        assertEquals("id-2", fixedIds.save(null, "Second", "prompt two", structuredOutput = false))
        assertEquals(listOf("id-1", "id-2"), profiles().filter { !it.isBuiltIn }.map { it.id })
    }

    @Test
    fun `a new profile gets an id and shows up after the built-ins`() = runTest {
        val id = useCase.save(null, "  My profile ", "Summarize like a pirate", structuredOutput = false)

        val created = profiles().last()
        assertEquals(id, created.id)
        assertEquals("My profile", created.name)
        assertEquals("Summarize like a pirate", created.basePrompt)
        assertFalse(created.isBuiltIn)
    }

    @Test
    fun `editing a built-in with an empty name keeps its localized name and the prompt as typed`() = runTest {
        useCase.save(CRITICAL_ANALYST_PROFILE_ID, "", "be skeptical ", structuredOutput = false)

        val profile = profiles().first { it.id == CRITICAL_ANALYST_PROFILE_ID }
        assertNull(profile.name)
        assertEquals("be skeptical ", profile.basePrompt)
        assertTrue(profile.isModified)
    }

    @Test
    fun `resetting a built-in restores the shipped prompt and keeps the selection`() = runTest {
        useCase.save(CRITICAL_ANALYST_PROFILE_ID, "", "changed", structuredOutput = false)
        useCase.select(CRITICAL_ANALYST_PROFILE_ID)

        useCase.deleteOrReset(CRITICAL_ANALYST_PROFILE_ID)

        val profile = profiles().first { it.id == CRITICAL_ANALYST_PROFILE_ID }
        assertEquals(builtInProfilePrompts.getValue(CRITICAL_ANALYST_PROFILE_ID), profile.basePrompt)
        assertFalse(profile.isModified)
        assertEquals(CRITICAL_ANALYST_PROFILE_ID, repository.prefs.value.selectedProfileId)
    }

    @Test
    fun `deleting the selected custom profile falls back to Default`() = runTest {
        val id = useCase.save(null, "Mine", "prompt", structuredOutput = false)
        useCase.select(id)

        useCase.deleteOrReset(id)

        assertTrue(profiles().none { it.id == id })
        assertEquals(DEFAULT_PROFILE_ID, repository.prefs.value.selectedProfileId)
    }

    @Test
    fun `the Default profile cannot be saved over`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { useCase.save(DEFAULT_PROFILE_ID, "x", "y", structuredOutput = false) }
        }
    }

    @Test
    fun `the structured output choice is saved and reset with the profile`() = runTest {
        useCase.save(CRITICAL_ANALYST_PROFILE_ID, "", "edited", structuredOutput = true)
        assertTrue(profiles().first { it.id == CRITICAL_ANALYST_PROFILE_ID }.structuredOutput)

        useCase.deleteOrReset(CRITICAL_ANALYST_PROFILE_ID)
        assertFalse(profiles().first { it.id == CRITICAL_ANALYST_PROFILE_ID }.structuredOutput)
    }

    // --- stamps and deletions for syncing ---

    private val clock = TestClock(now = 5_000L)
    private val changes = CountingSyncChangeListener()
    private val syncing = UpdateSummaryProfilesUseCase(repository, clock = clock, changes = changes)

    @Test
    fun `saving a profile stamps the time and tells the sync`() = runTest {
        val id = syncing.save(null, "Mine", "prompt", structuredOutput = false)

        assertEquals(5_000L, repository.prefs.value.profileEntries.single { it.id == id }.updatedAt)
        assertEquals(1, changes.count)
    }

    @Test
    fun `deleting a profile remembers the deletion and saving it again forgets it`() = runTest {
        val id = syncing.save(null, "Mine", "prompt", structuredOutput = false)
        clock.now = 6_000L

        syncing.deleteOrReset(id)

        assertEquals(listOf(ProfileDeletion(id, 6_000L)), repository.prefs.value.profileDeletions)
        assertEquals(2, changes.count)

        clock.now = 7_000L
        syncing.save(id, "Mine", "prompt again", structuredOutput = false)

        assertTrue(repository.prefs.value.profileDeletions.isEmpty())
        assertEquals(7_000L, repository.prefs.value.profileEntries.single().updatedAt)
    }

    @Test
    fun `resetting an edited built-in profile remembers the reset`() = runTest {
        syncing.save(CRITICAL_ANALYST_PROFILE_ID, "", "edited", structuredOutput = false)
        clock.now = 6_000L

        syncing.deleteOrReset(CRITICAL_ANALYST_PROFILE_ID)

        assertEquals(listOf(ProfileDeletion(CRITICAL_ANALYST_PROFILE_ID, 6_000L)), repository.prefs.value.profileDeletions)
    }

    @Test
    fun `resetting a built-in profile that was never edited changes nothing`() = runTest {
        syncing.deleteOrReset(CRITICAL_ANALYST_PROFILE_ID)

        assertTrue(repository.prefs.value.profileDeletions.isEmpty())
        assertEquals(0, changes.count)
    }
}
