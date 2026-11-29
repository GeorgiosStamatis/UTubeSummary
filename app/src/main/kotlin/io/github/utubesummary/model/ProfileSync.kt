package io.github.utubesummary.model

/** The profiles a device has and the profile deletions it remembers: what profile syncing exchanges. */
data class ProfileSyncState(
    val entries: List<ProfileEntry> = emptyList(),
    val deletions: List<ProfileDeletion> = emptyList(),
)
