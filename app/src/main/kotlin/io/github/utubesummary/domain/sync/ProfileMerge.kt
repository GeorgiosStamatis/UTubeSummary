package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.DEFAULT_PROFILE_ID
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.ProfileDeletion
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState

/** Total order used to pick between versions of a profile: the newest edit, then a fixed comparison of the content. */
private val profileOrder: Comparator<ProfileEntry> = compareBy<ProfileEntry> { it.updatedAt }
    .thenBy { it.name }
    .thenBy { it.basePrompt }
    .thenBy { it.structuredOutput }

/**
 * Merges the profiles of this device ([local]) with those written by the other devices ([remotes]).
 *
 * Rules (the same idea as for the History):
 * - Profiles with the same id are one profile; the newest edit wins, and equal edits are told apart by their
 *   content so that every device chooses the same one.
 * - A deletion removes the profile if it is not newer than the deletion; an edit made later brings it back.
 *   Deletions are forgotten after [HISTORY_DELETION_RETENTION_MILLIS].
 * - The Default profile is never synced.
 *
 * The outcome does not depend on the order of [remotes] and merging it again changes nothing. Profiles
 * already on this device keep their place in the list; new ones come after them.
 */
fun mergeProfiles(local: ProfileSyncState, remotes: List<ProfileSyncState>, now: Long): ProfileSyncState {
    val states = listOf(local) + remotes

    val deletedAt = HashMap<String, Long>()
    for (deletion in states.flatMap { it.deletions }) {
        if (now - deletion.deletedAt <= HISTORY_DELETION_RETENTION_MILLIS) {
            deletedAt.merge(deletion.id, deletion.deletedAt) { a, b -> maxOf(a, b) }
        }
    }

    val winners = states.flatMap { it.entries }
        .filter { it.id != DEFAULT_PROFILE_ID }
        .groupBy { it.id }
        .mapValues { (_, versions) -> versions.maxWith(profileOrder) }
        .filter { (id, winner) -> deletedAt[id]?.let { winner.updatedAt > it } ?: true }

    val position = local.entries.withIndex().associate { (index, entry) -> entry.id to index }
    val entries = winners.values.sortedWith(
        compareBy<ProfileEntry> { position[it.id] ?: Int.MAX_VALUE }.thenBy { it.updatedAt }.thenBy { it.id }
    )

    // A deletion that a newer edit has overtaken is no longer needed.
    val deletions = deletedAt
        .filter { (id, time) -> winners[id]?.let { it.updatedAt <= time } ?: true }
        .map { (id, time) -> ProfileDeletion(id, time) }
        .sortedBy { it.id }

    return ProfileSyncState(entries, deletions)
}
