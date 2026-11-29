package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.domain.sync.mergeHistory
import io.github.utubesummary.domain.sync.mergeProfiles
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncEntry
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.SyncNotice
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.isSyncFileName
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toHistoryDeletion
import io.github.utubesummary.model.toHistorySummary
import io.github.utubesummary.model.toProfileDeletion
import io.github.utubesummary.model.toProfileEntry
import io.github.utubesummary.model.toSyncProfile
import io.github.utubesummary.model.toSyncProfileDeletion
import io.github.utubesummary.model.toSyncDeletion
import io.github.utubesummary.model.toSyncEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** The entries of the sync file: the ones with a source (the others cannot be matched), in a stable order. */
internal fun List<HistorySummary>.toSyncEntries(): List<SyncEntry> =
    filter { historyEntryKey(it) != null }
        .sortedBy { historyEntryKey(it) }
        .map { it.toSyncEntry() }

/**
 * Synchronizes the History of this device with the other devices through the shared [SyncFolder].
 *
 * Every device writes only its own file (`history-<id>.json`) and reads all the others, so devices never
 * overwrite each other. A sync reads every other file first; if the folder cannot be read nothing is
 * merged and the result says why. Then the merge is applied, and this device's own file is written (only
 * when its content changed).
 */
class SyncHistoryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val preferences: UserPreferencesRepository,
    private val folder: SyncFolder,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(device: SyncDevice): SyncOutcome = withContext(ioDispatcher) {
        try {
            sync(device)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SyncOutcome.Failed(e.message ?: "The sync folder cannot be reached.")
        } catch (e: Exception) {
            SyncOutcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun sync(device: SyncDevice): SyncOutcome {
        val ownName = syncFileName(device.id)

        // 1. Read every other device's file. Nothing is changed before this succeeded.
        val remoteEntries = mutableListOf<List<HistorySummary>>()
        val remoteDeletions = mutableListOf<HistoryDeletion>()
        val remoteProfiles = mutableListOf<ProfileSyncState>()
        val notices = mutableListOf<SyncNotice>()
        for (file in folder.list().filter { isSyncFileName(it.name) && it.name != ownName }.sortedBy { it.name }) {
            when (val read = SyncFileCodec.decode(folder.read(file.name))) {
                is SyncFileReadResult.Ok -> {
                    remoteEntries += read.file.entries.mapNotNull { it.toHistorySummary() }
                    remoteDeletions += read.file.deletions.map { it.toHistoryDeletion() }
                    remoteProfiles += ProfileSyncState(
                        entries = read.file.profiles.map { it.toProfileEntry() },
                        deletions = read.file.profileDeletions.map { it.toProfileDeletion() },
                    )
                }

                is SyncFileReadResult.TooNew -> notices += SyncNotice.NewerVersion(read.deviceName)
                SyncFileReadResult.Invalid -> notices += SyncNotice.UnreadableFile(file.name)
            }
        }

        // 2. Forget old deletions, then merge this device's History with what the others wrote.
        val now = clock.nowMillis()
        historyRepository.pruneDeletions(now - HISTORY_DELETION_RETENTION_MILLIS)
        val localDeletions = historyRepository.getDeletions()
        val merge = mergeHistory(
            local = historyRepository.getAllSummaries(),
            remotes = remoteEntries,
            deletions = localDeletions + remoteDeletions,
        )
        if (merge.upserts.isNotEmpty() || merge.deleteIds.isNotEmpty()) {
            historyRepository.applySyncResult(merge.upserts, merge.deleteIds)
        }

        // The profiles are merged in one step with the preferences, so an edit made meanwhile is not lost.
        preferences.updateProfileSync { local -> mergeProfiles(local, remoteProfiles, now) }

        // 3. Publish this device's History (merged), only if it differs from what the folder already has.
        val profileState = preferences.preferencesFlow.first()
        val ownFile = SyncFile(
            deviceId = device.id,
            deviceName = device.name,
            writtenAt = now,
            entries = historyRepository.getAllSummaries().toSyncEntries(),
            deletions = historyRepository.getDeletions()
                .sortedWith(compareBy<HistoryDeletion>({ it.entryKey }, { it.variantKey }))
                .map { it.toSyncDeletion() },
            profiles = profileState.profileEntries.sortedBy { it.id }.map { it.toSyncProfile() },
            profileDeletions = profileState.profileDeletions.sortedBy { it.id }.map { it.toSyncProfileDeletion() },
        )
        if (!sameAsStored(ownName, ownFile)) {
            folder.write(ownName, SyncFileCodec.encode(ownFile))
        }

        return SyncOutcome.Synced(added = merge.addedEntries, removed = merge.removedEntries, notices = notices)
    }

    /** Whether the stored file already says the same (the time it was written does not count). */
    private suspend fun sameAsStored(ownName: String, ownFile: SyncFile): Boolean {
        if (folder.list().none { it.name == ownName }) return false
        val stored = (SyncFileCodec.decode(folder.read(ownName)) as? SyncFileReadResult.Ok)?.file ?: return false
        return stored.copy(writtenAt = ownFile.writtenAt) == ownFile
    }
}
