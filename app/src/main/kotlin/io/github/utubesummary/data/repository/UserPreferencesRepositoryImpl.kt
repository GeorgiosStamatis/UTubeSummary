package io.github.utubesummary.data.repository

import android.content.Context
import io.github.utubesummary.util.AppLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import io.github.utubesummary.data.local.datastore.userPreferencesDataStore
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.ProfileEntry
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.modelContextKey
import io.github.utubesummary.model.withSyncStatus
import io.github.utubesummary.util.DecodedSecret
import io.github.utubesummary.util.SecurityUtil
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "UserPreferencesRepo"

@Singleton
class UserPreferencesRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : UserPreferencesRepository {

    override val preferencesFlow: Flow<UserPreferences>
        get() = context.userPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(UserPreferences())
                } else {
                    throw exception
                }
            }
            .map { it.withDecryptedCookie() }

    /**
     * The BiliBili cookie is stored encrypted; callers always see the plain value.
     * An old plain-text cookie is encrypted on first read, and one that can no longer be
     * decrypted is dropped, which is the same as being logged out.
     */
    private suspend fun UserPreferences.withDecryptedCookie(): UserPreferences {
        if (bilibiliSessData.isEmpty()) return this
        return when (val decoded = SecurityUtil.codec.decode(bilibiliSessData, legacyIsPlain = true)) {
            is DecodedSecret.Value -> {
                if (decoded.needsMigration) {
                    runCatching { setBilibiliSessData(decoded.text, bilibiliSessDataExpires) }
                        .onFailure { AppLog.w(TAG, "Could not encrypt the stored BiliBili cookie", it) }
                }
                copy(bilibiliSessData = decoded.text)
            }

            DecodedSecret.Unreadable -> {
                AppLog.w(TAG, "Stored BiliBili cookie can't be decrypted; clearing it")
                clearBilibiliSessData()
                copy(bilibiliSessData = "", bilibiliSessDataExpires = 0L)
            }
        }
    }

    private suspend fun updatePreferences(transform: suspend (UserPreferences) -> UserPreferences) {
        context.userPreferencesDataStore.updateData { transform(it) }
    }

    override suspend fun setUseOriginalLanguage(value: Boolean) =
        updatePreferences { it.copy(useOriginalLanguage = value) }

    override suspend fun setSummaryLanguage(value: String) =
        updatePreferences { it.copy(summaryLanguage = value) }

    override suspend fun setDynamicColor(value: Boolean) =
        updatePreferences { it.copy(dynamicColor = value) }

    override suspend fun setShowThumbnails(value: Boolean) =
        updatePreferences { it.copy(showThumbnails = value) }

    override suspend fun setBackgroundNotifications(value: Boolean) =
        updatePreferences { it.copy(backgroundNotifications = value) }

    override suspend fun setNotificationPermissionAsked(value: Boolean) =
        updatePreferences { it.copy(notificationPermissionAsked = value) }

    override suspend fun setLogEnabled(value: Boolean) = updatePreferences { it.copy(logEnabled = value) }

    override suspend fun setLogLevel(value: String) = updatePreferences { it.copy(logLevel = value) }

    override suspend fun setLogFolderUri(value: String) = updatePreferences { it.copy(logFolderUri = value) }

    override suspend fun setLogKeepDays(value: Int) = updatePreferences { it.copy(logKeepDays = value) }

    override suspend fun setLogKeepMb(value: Int) = updatePreferences { it.copy(logKeepMb = value) }

    override suspend fun setTheme(value: Int) = updatePreferences { it.copy(theme = value) }

    override suspend fun setActiveProvider(value: String?) =
        updatePreferences { it.copy(activeProvider = value) }

    override suspend fun setProviderOrder(value: List<String>) =
        updatePreferences { it.copy(providerOrder = value) }

    override suspend fun setIsOnboarded(value: Boolean) =
        updatePreferences { it.copy(isOnboarded = value) }

    override suspend fun setShowLength(value: Boolean) =
        updatePreferences { it.copy(showLength = value) }

    override suspend fun setSummaryLength(value: String) =
        updatePreferences { it.copy(summaryLength = value) }

    override suspend fun setAutoExtractUrl(value: Boolean) =
        updatePreferences { it.copy(autoExtractUrl = value) }

    override suspend fun setBilibiliSessData(data: String, expires: Long) {
        // Throws SecureStorageException if it can't be encrypted: never store it as plain text.
        val encrypted = SecurityUtil.codec.encode(data)
        updatePreferences { it.copy(bilibiliSessData = encrypted, bilibiliSessDataExpires = expires) }
    }

    override suspend fun clearBilibiliSessData() =
        updatePreferences { it.copy(bilibiliSessData = "", bilibiliSessDataExpires = 0L) }

    override suspend fun setIsAppendMode(value: Boolean) =
        updatePreferences { it.copy(isAppendMode = value) }

    override suspend fun setCustomBasePrompt(value: String) =
        updatePreferences { it.copy(customBasePrompt = value) }

    override suspend fun setAdditionalSystemPrompt(value: String) =
        updatePreferences { it.copy(additionalSystemPrompt = value) }

    override suspend fun setProfileEntries(value: List<ProfileEntry>) =
        updatePreferences { it.copy(profileEntries = value) }

    override suspend fun setSelectedProfileId(value: String) =
        updatePreferences { it.copy(selectedProfileId = value) }

    override suspend fun setSyncSetup(enabled: Boolean, folderUri: String, deviceId: String, deviceName: String) =
        updatePreferences {
            it.copy(
                syncEnabled = enabled,
                syncFolderUri = folderUri,
                syncDeviceId = deviceId,
                syncDeviceName = deviceName,
            )
        }

    override suspend fun updateProfileSync(transform: (ProfileSyncState) -> ProfileSyncState) =
        updatePreferences { prefs ->
            val result = transform(ProfileSyncState(prefs.profileEntries, prefs.profileDeletions))
            prefs.copy(profileEntries = result.entries, profileDeletions = result.deletions)
        }

    override suspend fun setHistoryLatestOnly(value: Boolean) =
        updatePreferences { it.copy(historyLatestOnly = value) }

    override suspend fun setKeepSourceText(value: Boolean) =
        updatePreferences { it.copy(keepSourceText = value) }

    override suspend fun setModelContextTokens(provider: String, model: String, tokens: Int?) =
        updatePreferences { prefs ->
            val key = modelContextKey(provider, model)
            val updated = if (tokens == null) prefs.modelContextTokens - key else prefs.modelContextTokens + (key to tokens)
            prefs.copy(modelContextTokens = updated)
        }

    override suspend fun setBackupFolder(folderUri: String) =
        updatePreferences { it.copy(syncBackupFolderUri = folderUri) }

    override suspend fun setBackupStatus(time: Long, error: String) =
        updatePreferences { it.copy(syncBackupLastTime = time, syncBackupLastError = error) }

    override suspend fun setSyncDeviceName(value: String) =
        updatePreferences { it.copy(syncDeviceName = value) }

    override suspend fun setSyncWifiOnly(value: Boolean) =
        updatePreferences { it.copy(syncWifiOnly = value) }

    override suspend fun setSyncStatus(time: Long, added: Int, removed: Int, error: String) =
        updatePreferences { it.withSyncStatus(time, added, removed, error) }

    override suspend fun setSyncNoticeDismissed(value: Boolean) =
        updatePreferences { it.copy(syncNoticeDismissed = value) }
}
