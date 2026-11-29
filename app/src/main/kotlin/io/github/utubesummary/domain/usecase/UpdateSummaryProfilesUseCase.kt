package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.HistoryChangeListener
import io.github.utubesummary.domain.provider.IdGenerator
import io.github.utubesummary.domain.provider.NoHistoryChangeListener
import io.github.utubesummary.domain.provider.RandomIdGenerator
import io.github.utubesummary.domain.provider.SystemClock
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.llm.builtInProfilePrompts
import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Profile changes. Every save and delete is stamped with the time, so the devices that sync agree on the newest
 * edit, and tells the sync that there is something new to send.
 */
class UpdateSummaryProfilesUseCase @Inject constructor(
    private val repository: UserPreferencesRepository,
    private val ids: IdGenerator = RandomIdGenerator,
    private val clock: Clock = SystemClock,
    private val changes: HistoryChangeListener = NoHistoryChangeListener,
) {
    suspend fun select(profileId: String) {
        repository.setSelectedProfileId(profileId)
    }

    /** Creates a profile when [id] is null, otherwise updates (or overrides, for built-ins) [id]. */
    suspend fun save(id: String?, name: String, basePrompt: String, structuredOutput: Boolean): String {
        val profileId = id ?: ids.newId()
        require(profileId != DEFAULT_PROFILE_ID) { "The Default profile is edited in advanced setup" }
        // The prompt is stored as typed: trimming it would fight the editor while the user types.
        val entry = ProfileEntry(profileId, name.trim(), basePrompt, structuredOutput, updatedAt = clock.nowMillis())
        repository.updateProfileSync { state ->
            ProfileSyncState(
                entries = state.entries.filterNot { it.id == profileId } + entry,
                // Saved again after a deletion: the new edit is newer than the deletion.
                deletions = state.deletions.filterNot { it.id == profileId },
            )
        }
        changes.onHistoryChanged()
        return profileId
    }

    /** Deletes a custom profile or resets a built-in one to its shipped prompt. */
    suspend fun deleteOrReset(profileId: String) {
        val prefs = repository.preferencesFlow.first()
        val existed = prefs.profileEntries.any { it.id == profileId }
        if (existed) {
            val deletion = ProfileDeletion(profileId, clock.nowMillis())
            repository.updateProfileSync { state ->
                ProfileSyncState(
                    entries = state.entries.filterNot { it.id == profileId },
                    deletions = state.deletions.filterNot { it.id == profileId } + deletion,
                )
            }
            changes.onHistoryChanged()
        }
        val removed = profileId !in builtInProfilePrompts
        if (removed && prefs.selectedProfileId == profileId) {
            repository.setSelectedProfileId(DEFAULT_PROFILE_ID)
        }
    }
}
