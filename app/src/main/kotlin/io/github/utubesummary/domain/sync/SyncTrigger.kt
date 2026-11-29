package io.github.utubesummary.domain.sync

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.HistoryChangeListener
import io.github.utubesummary.domain.provider.SyncScheduler
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** A change waits this long before it is synced, so one burst of changes makes one sync. */
internal const val SYNC_AFTER_CHANGE_DELAY_MILLIS = 60_000L

/** Coming back to the app syncs only if the last sync ended at least this long ago. */
internal const val SYNC_FOREGROUND_MIN_INTERVAL_MILLIS = 5 * 60_000L

/**
 * Decides when History is synced by itself (only while sync is on):
 * - when the app comes to the foreground, unless a sync just ended;
 * - a minute after a change (each new change moves it back);
 * - when the app is left with a change that is not synced yet, at once.
 *
 * It only schedules; the sync itself runs in the background job, which stores how it went. A failed sync is
 * not retried by the job: the next trigger is the retry.
 */
@Singleton
class SyncTrigger @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val scheduler: SyncScheduler,
    private val clock: Clock,
) : HistoryChangeListener {

    @Volatile
    private var changePending = false

    /** The app came to the foreground. */
    suspend fun onAppForeground() {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled) return
        val sinceLastSync = clock.nowMillis() - prefs.syncLastTime
        if (sinceLastSync >= SYNC_FOREGROUND_MIN_INTERVAL_MILLIS) {
            scheduler.schedule(delayMillis = 0L, wifiOnly = prefs.syncWifiOnly)
        }
    }

    override suspend fun onHistoryChanged() {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled) return
        changePending = true
        scheduler.schedule(SYNC_AFTER_CHANGE_DELAY_MILLIS, prefs.syncWifiOnly)
    }

    /** A background sync is about to run: the changes made so far are part of it. */
    fun onSyncStarting() {
        changePending = false
    }

    /** The app was left: a change that is still waiting is synced now instead of after the minute. */
    suspend fun onAppBackground() {
        if (!changePending) return
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled) return
        changePending = false
        scheduler.schedule(delayMillis = 0L, wifiOnly = prefs.syncWifiOnly)
    }

    /**
     * Sync was turned off, or the Wi-Fi switch changed. Off drops the waiting sync; with sync on, a waiting
     * sync is replaced by one with the new network rule.
     */
    suspend fun onSettingsChanged() {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled) {
            changePending = false
            scheduler.cancel()
        } else if (changePending) {
            scheduler.schedule(SYNC_AFTER_CHANGE_DELAY_MILLIS, prefs.syncWifiOnly)
        }
    }
}
