package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.QUICK_BRIEF_PROFILE_ID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProfileMergeTest {

    private val now = 10_000_000L

    private fun profile(id: String, prompt: String, at: Long) =
        ProfileEntry(id = id, name = "Name $id", basePrompt = prompt, updatedAt = at)

    private fun state(vararg entries: ProfileEntry, deletions: List<ProfileDeletion> = emptyList()) =
        ProfileSyncState(entries.toList(), deletions)

    private fun merge(local: ProfileSyncState, vararg remotes: ProfileSyncState) =
        mergeProfiles(local, remotes.toList(), now)

    @Test
    fun `a profile of another device arrives`() {
        val merged = merge(state(profile("a", "mine", 100)), state(profile("b", "theirs", 200)))

        assertEquals(setOf("a", "b"), merged.entries.map { it.id }.toSet())
    }

    @Test
    fun `the newest edit of a profile wins, whichever side it is on`() {
        val old = state(profile("a", "old", 100))
        val new = state(profile("a", "new", 200))

        assertEquals("new", merge(old, new).entries.single().basePrompt)
        assertEquals("new", merge(new, old).entries.single().basePrompt)
    }

    @Test
    fun `equal edit times are decided the same way on every device`() {
        val one = state(profile("a", "prompt one", 100))
        val two = state(profile("a", "prompt two", 100))

        assertEquals(merge(one, two).entries, merge(two, one).entries)
    }

    @Test
    fun `a deletion removes a profile that is not newer than it`() {
        val merged = merge(
            state(profile("a", "mine", 100)),
            state(deletions = listOf(ProfileDeletion("a", 150))),
        )

        assertTrue(merged.entries.isEmpty())
        assertEquals(listOf(ProfileDeletion("a", 150)), merged.deletions)
    }

    @Test
    fun `a deletion and an edit at the same time leave the profile deleted`() {
        val merged = merge(
            state(profile("a", "mine", 150)),
            state(deletions = listOf(ProfileDeletion("a", 150))),
        )

        assertTrue(merged.entries.isEmpty())
    }

    @Test
    fun `an edit made after the deletion brings the profile back and drops the old deletion`() {
        val merged = merge(
            state(profile("a", "again", 300)),
            state(deletions = listOf(ProfileDeletion("a", 150))),
        )

        assertEquals("again", merged.entries.single().basePrompt)
        assertTrue(merged.deletions.isEmpty())
    }

    @Test
    fun `resetting a built-in profile removes its edited copy`() {
        val merged = merge(
            state(profile(QUICK_BRIEF_PROFILE_ID, "edited", 100)),
            state(deletions = listOf(ProfileDeletion(QUICK_BRIEF_PROFILE_ID, 200))),
        )

        assertTrue(merged.entries.isEmpty())
    }

    @Test
    fun `a deletion older than the retention is forgotten`() {
        val tooOld = now - HISTORY_DELETION_RETENTION_MILLIS - 1
        val merged = merge(
            state(profile("a", "old edit", 0)),
            state(deletions = listOf(ProfileDeletion("a", tooOld))),
        )

        assertEquals(listOf("a"), merged.entries.map { it.id })
        assertTrue(merged.deletions.isEmpty())
    }

    @Test
    fun `the Default profile is never synced`() {
        val merged = merge(state(profile(DEFAULT_PROFILE_ID, "x", 100)), state(profile(DEFAULT_PROFILE_ID, "y", 200)))

        assertTrue(merged.entries.isEmpty())
    }

    @Test
    fun `profiles of this device keep their place and new ones come after them`() {
        val merged = merge(
            state(profile("z", "last id first", 100), profile("m", "middle", 100)),
            state(profile("a", "new", 500)),
        )

        assertEquals(listOf("z", "m", "a"), merged.entries.map { it.id })
    }

    @Test
    fun `the order of the other devices does not matter and merging again changes nothing`() {
        val local = state(profile("a", "local", 100), deletions = listOf(ProfileDeletion("x", 50)))
        val one = state(profile("a", "one", 300), profile("b", "b1", 100))
        val two = state(profile("b", "b2", 200), profile("c", "c", 100), deletions = listOf(ProfileDeletion("c", 400)))

        val forward = merge(local, one, two)
        val backward = merge(local, two, one)

        assertEquals(forward.entries.toSet(), backward.entries.toSet())
        assertEquals(forward.deletions.toSet(), backward.deletions.toSet())
        val again = merge(forward, one, two)
        assertEquals(forward.entries.toSet(), again.entries.toSet())
        assertEquals(forward.deletions.toSet(), again.deletions.toSet())
    }
}
