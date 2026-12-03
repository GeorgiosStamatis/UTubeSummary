package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.DiscardingAppendable
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.domain.sync.readSyncFile
import io.github.utubesummary.domain.sync.readSyncFooter
import io.github.utubesummary.domain.sync.writeSyncFile
import io.github.utubesummary.domain.sync.mergeHistory
import io.github.utubesummary.domain.sync.mergeProfiles
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncHeader
import io.github.utubesummary.model.ProfileSyncState
import io.github.utubesummary.model.SyncNotice
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.isSyncFileName
import io.github.utubesummary.model.syncFileDeviceId
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.model.toHistoryDeletion
import io.github.utubesummary.model.toHistorySummary
import io.github.utubesummary.model.toProfileDeletion
import io.github.utubesummary.model.toProfileEntry
import io.github.utubesummary.model.toSyncProfile
import io.github.utubesummary.model.toSyncProfileDeletion
import io.github.utubesummary.model.toSyncDeletion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** A device whose file is written further ahead than this has a clock that is ahead. */
internal const val CLOCK_AHEAD_NOTICE_MILLIS = 10 * 60_000L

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
        val now = clock.nowMillis()
        for (file in folder.list().filter { isSyncFileName(it.name) && it.name != ownName }.sortedBy { it.name }) {
            // Only `history-<id>.json` is a device's file; a copy a cloud drive made is not merged.
            val nameId = syncFileDeviceId(file.name)
            if (nameId == null) {
                notices += SyncNotice.DuplicateFile(file.name)
                continue
            }
            when (val read = folder.readSyncFile(file.name)) {
                is SyncFileReadResult.Ok -> {
                    if (read.file.deviceId != nameId) {
                        notices += SyncNotice.DuplicateFile(file.name)
                        continue
                    }
                    // A file written "in the future" can only come from a clock that is ahead.
                    val aheadMillis = read.file.writtenAt - now
                    if (aheadMillis > CLOCK_AHEAD_NOTICE_MILLIS) {
                        notices += SyncNotice.ClockAhead(read.file.deviceName, (aheadMillis / 60_000L).toInt())
                    }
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
        val header = SyncHeader(deviceId = device.id, deviceName = device.name, writtenAt = now)
        val deletions = historyRepository.getDeletions()
            .sortedWith(compareBy<HistoryDeletion>({ it.entryKey }, { it.variantKey }))
            .map { it.toSyncDeletion() }
        val profiles = profileState.profileEntries.sortedBy { it.id }.map { it.toSyncProfile() }
        val profileDeletions = profileState.profileDeletions.sortedBy { it.id }.map { it.toSyncProfileDeletion() }
        // A first pass writes nothing and only finds out what the file would say; the file is written (in a
        // second pass) only when that differs from what the folder already has.
        val planned = writeSyncFile(DiscardingAppendable, header, historyRepository, deletions, profiles, profileDeletions)
        if (folder.readSyncFooter(ownName) != planned) {
            folder.writeSyncFile(ownName, header, historyRepository, deletions, profiles, profileDeletions)
        }

        return SyncOutcome.Synced(added = merge.addedEntries, removed = merge.removedEntries, notices = notices)
    }
}
