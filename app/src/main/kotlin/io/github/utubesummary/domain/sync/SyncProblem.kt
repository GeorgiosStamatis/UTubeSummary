package io.github.utubesummary.domain.sync

/** Failed syncs in a row after which the Home screen says that sync is not working. */
const val SYNC_PROBLEM_FAILURES = 3

/** A failed sync this long after the last successful one also shows the notice. */
const val SYNC_PROBLEM_AFTER_MILLIS = 24 * 60 * 60 * 1000L

/** Why sync is not working, for the card on the Home screen. */
data class SyncProblem(
    val failures: Int,
    /** When the last sync succeeded; 0 when none did yet. */
    val lastSuccessTime: Long,
    /** What the last failed sync reported; empty when only the folder access is known to be lost. */
    val error: String,
    /** Android no longer lets the app use the sync folder. */
    val folderAccessLost: Boolean,
)

/**
 * Whether Home shows "Sync is not working": sync is on, the card was not dismissed, and either [SYNC_PROBLEM_FAILURES]
 * syncs failed in a row or a sync failed while the last success is [SYNC_PROBLEM_AFTER_MILLIS] old. A first failure
 * after a long idle time is not enough alone (the next try is seconds away), and without any failure nothing is shown.
 */
fun shouldShowSyncProblem(
    enabled: Boolean,
    failures: Int,
    lastSuccessTime: Long,
    dismissed: Boolean,
    now: Long,
): Boolean = enabled && !dismissed && failures >= 1 &&
    (failures >= SYNC_PROBLEM_FAILURES || now - lastSuccessTime >= SYNC_PROBLEM_AFTER_MILLIS)
