package io.github.utubesummary.model

/** Something the user should know about after a sync, without the sync having failed. */
sealed interface SyncNotice {
    /** The file of [deviceName] was written by a newer version of the app and was not read. */
    data class NewerVersion(val deviceName: String?) : SyncNotice

    /** The file [fileName] is not a readable sync file and was skipped. */
    data class UnreadableFile(val fileName: String) : SyncNotice
}

/** The outcome of one sync. */
sealed interface SyncOutcome {
    /** Synchronized: [added] entries came from other devices, [removed] were deleted because of them. */
    data class Synced(
        val added: Int,
        val removed: Int,
        val notices: List<SyncNotice> = emptyList(),
    ) : SyncOutcome

    /** Nothing was merged into this device's History (the folder could not be reached or read). */
    data class Failed(val message: String) : SyncOutcome
}
