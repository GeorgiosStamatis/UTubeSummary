package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.DiscardingAppendable
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.domain.sync.readSyncFile
import io.github.utubesummary.domain.sync.readSyncFooter
import io.github.utubesummary.domain.sync.writeSyncFile
import io.github.utubesummary.domain.sync.mergeHistory
import io.github.utubesummary.domain.sync.mergeProfiles
import io.github.utubesummary.domain.sync.mergeQuestions
import io.github.utubesummary.domain.sync.syncLines
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.QuestionDeletion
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
import io.github.utubesummary.model.toHistoryQuestion
import io.github.utubesummary.model.toProfileEntry
import io.github.utubesummary.model.toQuestionDeletion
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
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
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
        val remoteQuestions = mutableListOf<List<HistoryQuestion>>()
        val remoteQuestionDeletions = mutableListOf<QuestionDeletion>()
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
                    remoteQuestions += read.file.questions.map { it.toHistoryQuestion() }
                    remoteQuestionDeletions += read.file.questionDeletions.map { it.toQuestionDeletion() }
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
        val localEntries = historyRepository.getAllSummaries()
        val merge = mergeHistory(
            local = localEntries,
            remotes = remoteEntries,
            deletions = localDeletions + remoteDeletions,
        )
        if (merge.upserts.isNotEmpty() || merge.deleteIds.isNotEmpty()) {
            historyRepository.applySyncResult(merge.upserts, merge.deleteIds)
        }

        // The questions follow the entries: an entry deletion removes the questions asked before it.
        val presentEntryKeys = (localEntries.filter { it.id !in merge.deleteIds } + merge.upserts)
            .mapNotNull { historyEntryKey(it) }
            .toSet()
        mergeQuestionsOf(remoteQuestions, remoteQuestionDeletions, localDeletions + remoteDeletions, presentEntryKeys, now)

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
        val questionLines = questionRepository.syncLines(now)
        val planned = writeSyncFile(
            DiscardingAppendable, header, historyRepository, deletions, profiles, profileDeletions,
            questionLines.questions, questionLines.deletions,
        )
        if (folder.readSyncFooter(ownName) != planned) {
            folder.writeSyncFile(
                ownName, header, historyRepository, deletions, profiles, profileDeletions,
                questionLines.questions, questionLines.deletions,
            )
        }

        return SyncOutcome.Synced(added = merge.addedEntries, removed = merge.removedEntries, notices = notices)
    }

    /** Merges this device's questions with those of the other files and stores what changed. */
    private suspend fun mergeQuestionsOf(
        remotes: List<List<HistoryQuestion>>,
        remoteDeletions: List<QuestionDeletion>,
        entryDeletions: List<HistoryDeletion>,
        presentEntryKeys: Set<String>,
        now: Long,
    ) {
        questionRepository.pruneDeletions(now - HISTORY_DELETION_RETENTION_MILLIS)
        val local = questionRepository.getAll()
        val localDeletions = questionRepository.getDeletions()
        val merged = mergeQuestions(local, remotes, localDeletions + remoteDeletions, entryDeletions, presentEntryKeys, now)
        val localById = local.associateBy { it.id }
        val keptIds = merged.questions.map { it.id }.toSet()
        val upserts = merged.questions.filter { localById[it.id] != it }
        val deleteIds = local.map { it.id }.filter { it !in keptIds }
        val deletionsChanged = merged.deletions.toSet() != localDeletions.toSet()
        if (upserts.isNotEmpty() || deleteIds.isNotEmpty() || deletionsChanged) {
            questionRepository.applySync(upserts, deleteIds, merged.deletions)
        }
    }
}
