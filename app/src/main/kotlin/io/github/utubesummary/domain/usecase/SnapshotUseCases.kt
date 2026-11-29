package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.SyncFileCodec
import io.github.utubesummary.domain.sync.SyncFileReadResult
import io.github.utubesummary.domain.sync.planRestore
import io.github.utubesummary.domain.sync.snapshotsToKeep
import io.github.utubesummary.domain.sync.utcDateOf
import io.github.utubesummary.model.SNAPSHOT_BEFORE_RESTORE_FILE
import io.github.utubesummary.model.SnapshotInfo
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.snapshotDate
import io.github.utubesummary.model.snapshotFileName
import io.github.utubesummary.model.toHistorySummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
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
        val now = clock.nowMillis()
        val today = utcDateOf(now)
        val existing = folder.list().mapNotNull { snapshotDate(it.name) }.toSet()
        if (today !in existing) {
            val file = SyncFile(
                deviceId = device.id,
                deviceName = device.name,
                writtenAt = now,
                entries = historyRepository.getAllSummaries().toSyncEntries(),
            )
            folder.write(snapshotFileName(today), SyncFileCodec.encode(file))
        }
        val keep = snapshotsToKeep(existing + today, today)
        existing.filter { it !in keep }.sorted().forEach { folder.delete(snapshotFileName(it)) }
    }
}

/** What listing the snapshots gave. */
sealed interface SnapshotListResult {
    /** The snapshots, the copy before the last restore first, then the days, newest first. */
    data class Loaded(val snapshots: List<SnapshotInfo>) : SnapshotListResult

    data class Failed(val message: String) : SnapshotListResult
}

class ListSnapshotsUseCase @Inject constructor(
    private val folder: SyncFolder,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): SnapshotListResult = withContext(ioDispatcher) {
        try {
            val names = folder.list().map { it.name }
            val daily = names.mapNotNull { name -> snapshotDate(name)?.let { SnapshotInfo(name, it) } }
                .sortedByDescending { it.date }
            val beforeRestore = names.filter { it == SNAPSHOT_BEFORE_RESTORE_FILE }.map { SnapshotInfo(it, null) }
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
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(fileName: String): SnapshotReadResult = withContext(ioDispatcher) {
        try {
            when (val read = SyncFileCodec.decode(folder.read(fileName))) {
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
        val safetyCopy = SyncFile(
            deviceId = device.id,
            deviceName = device.name,
            writtenAt = now,
            entries = current.toSyncEntries(),
        )
        folder.write(SNAPSHOT_BEFORE_RESTORE_FILE, SyncFileCodec.encode(safetyCopy))

        val plan = planRestore(current, snapshot.entries.mapNotNull { it.toHistorySummary() }, now)
        historyRepository.restoreHistory(plan.upserts, plan.deleteIds, plan.deletions)
    }
}
