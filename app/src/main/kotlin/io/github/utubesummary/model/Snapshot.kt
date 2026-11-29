package io.github.utubesummary.model

import java.time.LocalDate

/** Where a snapshot is read from. */
enum class SnapshotSource {
    /** The sync folder. */
    Sync,

    /** The optional backup folder. */
    Backup,
}

/** A snapshot file, as the Snapshots screen lists it. */
data class SnapshotInfo(
    val fileName: String,
    /** The day of a daily snapshot; null for the copy made before the last restore. */
    val date: LocalDate?,
    val source: SnapshotSource = SnapshotSource.Sync,
) {
    val isBeforeRestore: Boolean get() = fileName == SNAPSHOT_BEFORE_RESTORE_FILE
}
