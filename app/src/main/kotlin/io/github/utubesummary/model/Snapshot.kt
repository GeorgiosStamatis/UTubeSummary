package io.github.utubesummary.model

import java.time.LocalDate

/** A snapshot file in the sync folder, as the Snapshots screen lists it. */
data class SnapshotInfo(
    val fileName: String,
    /** The day of a daily snapshot; null for the copy made before the last restore. */
    val date: LocalDate?,
) {
    val isBeforeRestore: Boolean get() = fileName == SNAPSHOT_BEFORE_RESTORE_FILE
}
