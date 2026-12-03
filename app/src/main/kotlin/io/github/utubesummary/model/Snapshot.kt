package io.github.utubesummary.model

import java.time.Instant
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
    /** The day of a daily snapshot; null for a copy made before a restore. */
    val date: LocalDate?,
    val source: SnapshotSource = SnapshotSource.Sync,
    /** When the restore happened, for a copy made before a restore (null for the old single copy, which has no time). */
    val restoredAt: Instant? = null,
) {
    val isBeforeRestore: Boolean get() = isBeforeRestoreFileName(fileName)
}
