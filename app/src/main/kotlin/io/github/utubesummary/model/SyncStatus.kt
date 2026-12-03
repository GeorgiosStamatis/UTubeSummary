package io.github.utubesummary.model

/**
 * The preferences after a sync ended at [time]. A success clears the failure count and remembers the time; a failure
 * counts one more. Both show the "sync is not working" card again if it was dismissed (a new outcome is news).
 * [error] is empty for a success. Turning sync off and on again does not reset the count: if it still fails, it
 * is still failing.
 */
fun UserPreferences.withSyncStatus(time: Long, added: Int, removed: Int, error: String): UserPreferences =
    copy(
        syncLastTime = time,
        syncLastAdded = added,
        syncLastRemoved = removed,
        syncLastError = error,
        syncFailures = if (error.isEmpty()) 0 else syncFailures + 1,
        syncLastSuccessTime = if (error.isEmpty()) time else syncLastSuccessTime,
        syncNoticeDismissed = false,
    )
