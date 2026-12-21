package io.github.utubesummary.domain.repository

import kotlinx.coroutines.flow.Flow
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.UserPreferences

interface UserPreferencesRepository {
    val preferencesFlow: Flow<UserPreferences>

    suspend fun setUseOriginalLanguage(value: Boolean)
    suspend fun setSummaryLanguage(value: String)
    suspend fun setDynamicColor(value: Boolean)
    suspend fun setShowThumbnails(value: Boolean)
    suspend fun setBackgroundNotifications(value: Boolean)
    suspend fun setNotificationPermissionAsked(value: Boolean)
    suspend fun setLogEnabled(value: Boolean)
    suspend fun setLogLevel(value: String)
    suspend fun setLogFolderUri(value: String)
    suspend fun setLogKeepDays(value: Int)
    suspend fun setLogKeepMb(value: Int)
    suspend fun setTheme(value: Int)
    suspend fun setActiveProvider(value: String?)
    suspend fun setProviderOrder(value: List<String>)
    suspend fun setIsOnboarded(value: Boolean)
    suspend fun setShowLength(value: Boolean)
    suspend fun setSummaryLength(value: String)
    suspend fun setAutoExtractUrl(value: Boolean)
    suspend fun setBilibiliSessData(data: String, expires: Long)
    suspend fun clearBilibiliSessData()
    suspend fun setIsAppendMode(value: Boolean)
    suspend fun setCustomBasePrompt(value: String)
    suspend fun setAdditionalSystemPrompt(value: String)
    suspend fun setProfileEntries(value: List<ProfileEntry>)
    suspend fun setSelectedProfileId(value: String)

    /** Turns History sync on or off and stores the folder and this device's id and name. */
    suspend fun setSyncSetup(enabled: Boolean, folderUri: String, deviceId: String, deviceName: String)

    suspend fun setSyncDeviceName(value: String)

    /** Changes the synced profiles and the remembered profile deletions in one step, so no edit is lost. */
    suspend fun updateProfileSync(transform: (ProfileSyncState) -> ProfileSyncState)

    /** Lets automatic syncs run on an unmetered network (Wi-Fi) only. */
    suspend fun setSyncWifiOnly(value: Boolean)

    /** Remembers that the one-time clean-up of the History (one summary per entry) has run. */
    suspend fun setHistoryLatestOnly(value: Boolean)

    /** Turns saving the text of summaries (for questions about History entries) on or off. */
    suspend fun setKeepSourceText(value: Boolean)

    /** Stores the context window the user entered for [model] of [provider]; null removes it (automatic). */
    suspend fun setModelContextTokens(provider: String, model: String, tokens: Int?)

    /** Sets the optional backup folder; an empty [folderUri] means none. */
    suspend fun setBackupFolder(folderUri: String)

    /** Stores how the last backup went; an empty [error] means it worked. */
    suspend fun setBackupStatus(time: Long, error: String)

    /** Stores how the last sync went; an empty [error] means it worked. */
    suspend fun setSyncStatus(time: Long, added: Int, removed: Int, error: String)

    /** Hides the "sync is not working" card until the next sync ends (see `withSyncStatus`). */
    suspend fun setSyncNoticeDismissed(value: Boolean)
}
