package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.toHistoryQuestion
import io.github.utubesummary.domain.sync.syncLines
import io.github.utubesummary.domain.sync.planQuestionRestore
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.provider.BackupFolder
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.beforeRestoreCopiesToDelete
import io.github.utubesummary.domain.sync.readSyncFile
import io.github.utubesummary.domain.sync.writeSyncFile
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.domain.sync.planRestore
import io.github.utubesummary.domain.sync.snapshotsToKeep
import io.github.utubesummary.domain.sync.utcDateOf
import io.github.utubesummary.model.beforeRestoreFileName
import io.github.utubesummary.model.beforeRestoreInstant
import io.github.utubesummary.model.isBeforeRestoreFileName
import io.github.utubesummary.model.isSnapshotCopyName
import io.github.utubesummary.model.SnapshotInfo
import io.github.utubesummary.model.SnapshotSource
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncHeader
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.snapshotDate
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.model.toHistorySummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

/**
 * Writes the daily snapshot after a successful sync: a dated copy of the merged History in the sync folder,
 * at most one per day for all devices (one written by another device counts), and deletes the snapshots that
 * are no longer kept. A problem here never fails the sync; it is tried again at the next one.
 */
class SnapshotHistoryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val folder: SyncFolder,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    suspend operator fun invoke(device: SyncDevice): Unit = withContext(ioDispatcher) {
        try {
            snapshot(device)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort: the next sync tries again.
        }
    }

    private suspend fun snapshot(device: SyncDevice) {
        writeDailySnapshot(folder, historyRepository, device, clock.nowMillis(), questionRepository)
    }
}

/**
 * Makes sure [folder] holds the snapshot of today (written from the History if it is missing) and deletes the
 * snapshots that are no longer kept. Used for the sync folder and for the backup folder.
 */
internal suspend fun writeDailySnapshot(
    folder: SyncFolder,
    historyRepository: HistoryRepository,
    device: SyncDevice,
    now: Long,
    questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    val today = utcDateOf(now)
    val files = folder.list()
    val existing = files.mapNotNull { snapshotDate(it.name) }.toSet()
    if (today !in existing) {
        val header = SyncHeader(deviceId = device.id, deviceName = device.name, writtenAt = now)
        val questions = questionRepository.syncLines(now)
        folder.writeSyncFile(
            snapshotFileName(today), header, historyRepository,
            questions = questions.questions, questionDeletions = questions.deletions,
        )
    }
    val keep = snapshotsToKeep(existing + today)
    existing.filter { it !in keep }.sorted().forEach { folder.delete(snapshotFileName(it)) }
    // Copies of a snapshot that a cloud drive made when two writes met are not listed anywhere: delete them.
    files.filter { isSnapshotCopyName(it.name) }.forEach { folder.delete(it.name) }
}

/** What listing the snapshots gave. */
sealed interface SnapshotListResult {
    /** The snapshots, the copy before the last restore first, then the days, newest first. */
    data class Loaded(val snapshots: List<SnapshotInfo>) : SnapshotListResult

    data class Failed(val message: String) : SnapshotListResult
}

/** Lists the snapshots of the sync folder, or of the backup folder when [source] says so. */
class ListSnapshotsUseCase @Inject constructor(
    private val folder: SyncFolder,
    @BackupFolder private val backupFolder: SyncFolder,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(source: SnapshotSource = SnapshotSource.Sync): SnapshotListResult = withContext(ioDispatcher) {
        try {
            val names = (if (source == SnapshotSource.Sync) folder else backupFolder).list().map { it.name }
            val daily = names.mapNotNull { name -> snapshotDate(name)?.let { SnapshotInfo(name, it, source) } }
                .sortedByDescending { it.date }
            // The copies made before a restore are only written into the sync folder; the newest comes first.
            val beforeRestore = names.filter { isBeforeRestoreFileName(it) }
                .map { SnapshotInfo(it, null, source, restoredAt = beforeRestoreInstant(it)) }
                .sortedByDescending { it.restoredAt ?: Instant.MIN }
            SnapshotListResult.Loaded(beforeRestore + daily)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SnapshotListResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}

/** What reading one snapshot gave. */
sealed interface SnapshotReadResult {
    data class Ready(val snapshot: SyncFile) : SnapshotReadResult

    /** Written by a newer version of the app, so this one does not restore it. */
    data class TooNew(val deviceName: String?) : SnapshotReadResult

    data object Invalid : SnapshotReadResult

    data class Failed(val message: String) : SnapshotReadResult
}

class ReadSnapshotUseCase @Inject constructor(
    private val folder: SyncFolder,
    @BackupFolder private val backupFolder: SyncFolder,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(
        fileName: String,
        source: SnapshotSource = SnapshotSource.Sync,
    ): SnapshotReadResult = withContext(ioDispatcher) {
        try {
            val from = if (source == SnapshotSource.Sync) folder else backupFolder
            when (val read = from.readSyncFile(fileName)) {
                is SyncFileReadResult.Ok -> SnapshotReadResult.Ready(read.file)
                is SyncFileReadResult.TooNew -> SnapshotReadResult.TooNew(read.deviceName)
                SyncFileReadResult.Invalid -> SnapshotReadResult.Invalid
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SnapshotReadResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}

/** What a restore led to. */
sealed interface RestoreResult {
    /** The History of this device now equals the snapshot; [syncOutcome] is the sync that followed. */
    data class Restored(val entries: Int, val syncOutcome: SyncOutcome) : RestoreResult

    /** A sync is running right now; nothing was changed. */
    data object Busy : RestoreResult

    /** Sync is off; nothing was changed. */
    data object NotEnabled : RestoreResult

    /** The restore did not start (for example the copy of the current History could not be written). */
    data class Failed(val message: String) : RestoreResult
}

/**
 * Replaces this device's History with [snapshot]. First the current History is saved as the copy "before last
 * restore" (without it nothing is changed), then the History is replaced, then a sync runs at once so the
 * other devices follow (see [planRestore]).
 */
class RestoreSnapshotUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val folder: SyncFolder,
    private val preferences: UserPreferencesRepository,
    private val syncNow: SyncNowUseCase,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    suspend operator fun invoke(snapshot: SyncFile): RestoreResult = withContext(ioDispatcher) {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled || prefs.syncDeviceId.isBlank()) return@withContext RestoreResult.NotEnabled
        val device = SyncDevice(prefs.syncDeviceId, prefs.syncDeviceName)
        val result = syncNow.exclusive { syncAgain ->
            try {
                restore(snapshot, device)
                RestoreResult.Restored(
                    entries = snapshot.entries.count { it.toHistorySummary() != null },
                    syncOutcome = (syncAgain() as? SyncNowResult.Done)?.outcome ?: SyncOutcome.Failed("Sync did not run."),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                RestoreResult.Failed(e.message ?: "The sync folder cannot be reached.")
            }
        }
        result ?: RestoreResult.Busy
    }

    private suspend fun restore(snapshot: SyncFile, device: SyncDevice) {
        val now = clock.nowMillis()
        val current = historyRepository.getAllSummaries()
        val header = SyncHeader(deviceId = device.id, deviceName = device.name, writtenAt = now)
        val questionLines = questionRepository.syncLines(now)
        folder.writeSyncFile(
            beforeRestoreFileName(Instant.ofEpochMilli(now)), header, historyRepository,
            questions = questionLines.questions, questionDeletions = questionLines.deletions,
        )
        // Only the newest few copies are kept; failing to delete an old one never stops the restore.
        try {
            beforeRestoreCopiesToDelete(folder.list().map { it.name }).forEach { folder.delete(it) }
        } catch (e: IOException) {
            // Tried again at the next restore.
        }

        val plan = planRestore(current, snapshot.entries.mapNotNull { it.toHistorySummary() }, now)
        historyRepository.restoreHistory(plan.upserts, plan.deleteIds, plan.deletions)

        // The questions follow: the snapshot's come back dated after the restore, the others are deleted.
        val questionPlan = planQuestionRestore(
            current = questionRepository.getAll(),
            snapshot = snapshot.questions.map { it.toHistoryQuestion() },
            now = now,
        )
        questionRepository.applySync(questionPlan.upserts, questionPlan.deleteIds, questionPlan.deletions)
    }
}
