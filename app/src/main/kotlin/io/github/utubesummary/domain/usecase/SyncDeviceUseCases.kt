package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.model.SyncDeviceInfo
import io.github.utubesummary.model.SyncDeviceProblem
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.isSyncFileName
import io.github.utubesummary.model.syncFileDeviceId
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toHistoryDeletion
import io.github.utubesummary.model.toQuestionDeletion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** What listing the other devices gave. */
sealed interface SyncDevicesResult {
    data class Loaded(val devices: List<SyncDeviceInfo>) : SyncDevicesResult

    data class Failed(val message: String) : SyncDevicesResult
}

/** The other devices that use the sync folder: one per `history-<id>.json` file that is not this device's. */
class ListSyncDevicesUseCase @Inject constructor(
    private val folder: SyncFolder,
    private val preferences: UserPreferencesRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): SyncDevicesResult = withContext(ioDispatcher) {
        try {
            val ownName = syncFileName(preferences.preferencesFlow.first().syncDeviceId)
            val devices = folder.list()
                .filter { isSyncFileName(it.name) && it.name != ownName && syncFileDeviceId(it.name) != null }
                .sortedBy { it.name }
                .mapNotNull { file -> describe(file.name) }
                .sortedByDescending { it.writtenAt }
            SyncDevicesResult.Loaded(devices)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncDevicesResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** The device that wrote [fileName], or null when the file belongs to another device than its name says (a copy). */
    private suspend fun describe(fileName: String): SyncDeviceInfo? =
        when (val read = SyncFileCodec.decode(folder.read(fileName))) {
            is SyncFileReadResult.Ok -> if (read.file.deviceId != syncFileDeviceId(fileName)) null else SyncDeviceInfo(
                fileName = fileName,
                deviceName = read.file.deviceName,
                writtenAt = read.file.writtenAt,
                entryCount = read.file.entries.size,
            )

            is SyncFileReadResult.TooNew ->
                SyncDeviceInfo(fileName, read.deviceName, problem = SyncDeviceProblem.NewerVersion)

            SyncFileReadResult.Invalid ->
                SyncDeviceInfo(fileName, deviceName = null, problem = SyncDeviceProblem.Unreadable)
        }
}

/** What forgetting a device led to. */
sealed interface ForgetDeviceResult {
    /** The file is deleted; [syncOutcome] is the sync that followed. */
    data class Forgotten(val syncOutcome: SyncOutcome) : ForgetDeviceResult

    /** A sync is running right now; nothing was changed. */
    data object Busy : ForgetDeviceResult

    /** Sync is off; nothing was changed. */
    data object NotEnabled : ForgetDeviceResult

    /** This device's own file cannot be forgotten. */
    data object OwnDevice : ForgetDeviceResult

    /** Nothing was deleted. */
    data class Failed(val message: String) : ForgetDeviceResult
}

/**
 * Forgets a device: deletes its file from the sync folder. Before that a sync merges everything the file holds
 * into this device, and the deletions the file remembers are taken over, so they keep reaching the other
 * devices; after it a sync writes this device's file again. If the device is still in use, it writes its file
 * at its next sync and is back.
 */
class ForgetSyncDeviceUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val folder: SyncFolder,
    private val preferences: UserPreferencesRepository,
    private val syncNow: SyncNowUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    suspend operator fun invoke(fileName: String): ForgetDeviceResult = withContext(ioDispatcher) {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled || prefs.syncDeviceId.isBlank()) return@withContext ForgetDeviceResult.NotEnabled
        if (fileName == syncFileName(prefs.syncDeviceId)) return@withContext ForgetDeviceResult.OwnDevice
        if (!isSyncFileName(fileName)) return@withContext ForgetDeviceResult.Failed("Not a device file: $fileName")

        val result = syncNow.exclusive { syncAgain ->
            try {
                forget(fileName, syncAgain)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ForgetDeviceResult.Failed(e.message ?: "The sync folder cannot be reached.")
            }
        }
        result ?: ForgetDeviceResult.Busy
    }

    private suspend fun forget(fileName: String, syncAgain: suspend () -> SyncNowResult): ForgetDeviceResult {
        // 1. Merge everything the file holds into this device. If that fails the file is not deleted.
        val before = (syncAgain() as? SyncNowResult.Done)?.outcome
        if (before !is SyncOutcome.Synced) {
            return ForgetDeviceResult.Failed((before as? SyncOutcome.Failed)?.message ?: "Sync did not run.")
        }

        // 2. Keep passing on what that device had deleted. (Its profile deletions came in with the sync.)
        val read = SyncFileCodec.decode(folder.read(fileName))
        if (read is SyncFileReadResult.Ok) {
            historyRepository.recordDeletions(read.file.deletions.map { it.toHistoryDeletion() })
            questionRepository.recordDeletions(read.file.questionDeletions.map { it.toQuestionDeletion() })
        }

        // 3. Delete the file, then write this device's file with what was taken over.
        folder.delete(fileName)
        val after = (syncAgain() as? SyncNowResult.Done)?.outcome ?: SyncOutcome.Failed("Sync did not run.")
        return ForgetDeviceResult.Forgotten(after)
    }
}
