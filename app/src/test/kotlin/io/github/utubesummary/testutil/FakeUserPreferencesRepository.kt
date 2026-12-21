package io.github.utubesummary.testutil

import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.modelContextKey
import io.github.utubesummary.model.withSyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory preferences for tests; every setter writes into [prefs]. */
class FakeUserPreferencesRepository : UserPreferencesRepository {
    val prefs = MutableStateFlow(UserPreferences())

    override val preferencesFlow: Flow<UserPreferences> = prefs

    private fun update(transform: (UserPreferences) -> UserPreferences) {
        prefs.value = transform(prefs.value)
    }

    override suspend fun setUseOriginalLanguage(value: Boolean) = update { it.copy(useOriginalLanguage = value) }
    override suspend fun setSummaryLanguage(value: String) = update { it.copy(summaryLanguage = value) }
    override suspend fun setDynamicColor(value: Boolean) = update { it.copy(dynamicColor = value) }
    override suspend fun setShowThumbnails(value: Boolean) = update { it.copy(showThumbnails = value) }
    override suspend fun setBackgroundNotifications(value: Boolean) = update { it.copy(backgroundNotifications = value) }
    override suspend fun setLogEnabled(value: Boolean) = update { it.copy(logEnabled = value) }
    override suspend fun setLogLevel(value: String) = update { it.copy(logLevel = value) }
    override suspend fun setLogFolderUri(value: String) = update { it.copy(logFolderUri = value) }
    override suspend fun setLogKeepDays(value: Int) = update { it.copy(logKeepDays = value) }
    override suspend fun setLogKeepMb(value: Int) = update { it.copy(logKeepMb = value) }
    override suspend fun setNotificationPermissionAsked(value: Boolean) = update { it.copy(notificationPermissionAsked = value) }
    override suspend fun setTheme(value: Int) = update { it.copy(theme = value) }
    override suspend fun setActiveProvider(value: String?) = update { it.copy(activeProvider = value) }
    override suspend fun setProviderOrder(value: List<String>) = update { it.copy(providerOrder = value) }
    override suspend fun setIsOnboarded(value: Boolean) = update { it.copy(isOnboarded = value) }
    override suspend fun setShowLength(value: Boolean) = update { it.copy(showLength = value) }
    override suspend fun setSummaryLength(value: String) = update { it.copy(summaryLength = value) }
    override suspend fun setAutoExtractUrl(value: Boolean) = update { it.copy(autoExtractUrl = value) }
    override suspend fun setBilibiliSessData(data: String, expires: Long) =
        update { it.copy(bilibiliSessData = data, bilibiliSessDataExpires = expires) }

    override suspend fun clearBilibiliSessData() =
        update { it.copy(bilibiliSessData = "", bilibiliSessDataExpires = 0L) }

    override suspend fun setIsAppendMode(value: Boolean) = update { it.copy(isAppendMode = value) }
    override suspend fun setCustomBasePrompt(value: String) = update { it.copy(customBasePrompt = value) }
    override suspend fun setAdditionalSystemPrompt(value: String) =
        update { it.copy(additionalSystemPrompt = value) }

    override suspend fun setProfileEntries(value: List<ProfileEntry>) = update { it.copy(profileEntries = value) }
    override suspend fun setSelectedProfileId(value: String) = update { it.copy(selectedProfileId = value) }

    override suspend fun setSyncSetup(enabled: Boolean, folderUri: String, deviceId: String, deviceName: String) =
        update {
            it.copy(
                syncEnabled = enabled,
                syncFolderUri = folderUri,
                syncDeviceId = deviceId,
                syncDeviceName = deviceName,
            )
        }

    override suspend fun setSyncDeviceName(value: String) = update { it.copy(syncDeviceName = value) }

    override suspend fun setHistoryLatestOnly(value: Boolean) = update { it.copy(historyLatestOnly = value) }

    override suspend fun setModelContextTokens(provider: String, model: String, tokens: Int?) = update { prefs ->
        val key = modelContextKey(provider, model)
        prefs.copy(modelContextTokens = if (tokens == null) prefs.modelContextTokens - key else prefs.modelContextTokens + (key to tokens))
    }

    override suspend fun setKeepSourceText(value: Boolean) = update { it.copy(keepSourceText = value) }

    override suspend fun setBackupFolder(folderUri: String) = update { it.copy(syncBackupFolderUri = folderUri) }

    override suspend fun setBackupStatus(time: Long, error: String) =
        update { it.copy(syncBackupLastTime = time, syncBackupLastError = error) }

    override suspend fun updateProfileSync(transform: (ProfileSyncState) -> ProfileSyncState) = update { prefs ->
        val result = transform(ProfileSyncState(prefs.profileEntries, prefs.profileDeletions))
        prefs.copy(profileEntries = result.entries, profileDeletions = result.deletions)
    }

    override suspend fun setSyncWifiOnly(value: Boolean) = update { it.copy(syncWifiOnly = value) }

    override suspend fun setSyncStatus(time: Long, added: Int, removed: Int, error: String) =
        update { it.withSyncStatus(time, added, removed, error) }

    override suspend fun setSyncNoticeDismissed(value: Boolean) = update { it.copy(syncNoticeDismissed = value) }
}
