package io.github.utubesummary.domain.provider

/**
 * Runs a History sync later, in the background, even when the app is closed in the meantime. There is at
 * most one waiting sync: scheduling again replaces the one that is waiting.
 */
interface SyncScheduler {
    /**
     * Starts a sync after [delayMillis]. With [wifiOnly] the sync waits for an unmetered network (Wi-Fi),
     * otherwise for any network.
     */
    fun schedule(delayMillis: Long, wifiOnly: Boolean)

    /** Drops the waiting sync, if any. */
    fun cancel()
}

/** Told when the user changed the History or the profiles on this device (not when a sync did). */
interface SyncChangeListener {
    suspend fun onHistoryChanged()
}

/** Ignores every change; for code that does not take part in syncing (and for tests). */
object NoSyncChangeListener : SyncChangeListener {
    override suspend fun onHistoryChanged() = Unit
}
