package io.github.utubesummary.model

/**
 * The preferences after a sync ended at [time]. A success clears the failure count and remembers the time; a failure
 * counts one more. Both show the "sync is not working" card again if it was dismissed (a new outcome is news).
 * [error] is empty for a success.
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

/** The preferences after sync was turned on or off (or its folder or device changed): the sync history starts over. */
fun UserPreferences.withSyncSetup(
    enabled: Boolean,
    folderUri: String,
    deviceId: String,
    deviceName: String,
): UserPreferences = copy(
    syncEnabled = enabled,
    syncFolderUri = folderUri,
    syncDeviceId = deviceId,
    syncDeviceName = deviceName,
    syncFailures = 0,
    syncLastSuccessTime = 0L,
    syncNoticeDismissed = false,
)
