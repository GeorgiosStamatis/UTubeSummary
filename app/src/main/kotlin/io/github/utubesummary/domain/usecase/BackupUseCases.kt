package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.provider.BackupFolder
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.provider.SyncFolderAccess
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFolderCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Keeps the daily snapshot in the optional backup folder (another cloud) as well, with the same retention.
 * It runs after a successful sync, does nothing when no backup folder is set, and never throws: how it went
 * (time, or the error) is stored for the Sync screen.
 */
class BackupHistoryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    @BackupFolder private val backupFolder: SyncFolder,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    suspend operator fun invoke(device: SyncDevice): Unit = withContext(ioDispatcher) {
        if (preferences.preferencesFlow.first().syncBackupFolderUri.isBlank()) return@withContext
        try {
            writeDailySnapshot(backupFolder, historyRepository, device, clock.nowMillis(), questionRepository)
            preferences.setBackupStatus(clock.nowMillis(), error = "")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            preferences.setBackupStatus(clock.nowMillis(), error = e.message ?: e.javaClass.simpleName)
        }
    }
}

/** What choosing a backup folder led to. */
sealed interface SetBackupResult {
    /** The folder is set; the first backup was made if sync is on. */
    data object Enabled : SetBackupResult

    /** The backup folder must not be the sync folder; nothing changed. */
    data object SameAsSyncFolder : SetBackupResult

    /** The folder did not pass the check; nothing changed. */
    data class FolderRejected(val check: SyncFolderCheck) : SetBackupResult
}

/**
 * Sets the backup folder after the same check as for the sync folder, and makes the first backup at once.
 * If the folder does not work, the old setting stays.
 */
class SetBackupFolderUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val folderAccess: SyncFolderAccess,
    private val checkFolder: CheckSyncFolderUseCase,
    @BackupFolder private val backupFolder: SyncFolder,
    private val backup: BackupHistoryUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(folderUri: String): SetBackupResult = withContext(ioDispatcher) {
        val before = preferences.preferencesFlow.first()
        if (folderUri == before.syncFolderUri) return@withContext SetBackupResult.SameAsSyncFolder

        val check = try {
            folderAccess.grantAccess(folderUri)
            // The folder is read from the stored address, so it is stored for the check.
            preferences.setBackupFolder(folderUri)
            checkFolder.check(backupFolder)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { preferences.setBackupFolder(before.syncBackupFolderUri) }
            throw e
        } catch (e: SecurityException) {
            SyncFolderCheck.Unreachable(e.message.orEmpty())
        }

        if (check != SyncFolderCheck.Ok) {
            preferences.setBackupFolder(before.syncBackupFolderUri)
            return@withContext SetBackupResult.FolderRejected(check)
        }

        preferences.setBackupStatus(time = 0L, error = "")
        if (before.syncEnabled && before.syncDeviceId.isNotBlank()) {
            backup(SyncDevice(before.syncDeviceId, before.syncDeviceName))
        }
        SetBackupResult.Enabled
    }
}

/** Stops backing up into the second folder. The files in it stay. */
class RemoveBackupFolderUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke() {
        preferences.setBackupFolder("")
        preferences.setBackupStatus(time = 0L, error = "")
    }
}
