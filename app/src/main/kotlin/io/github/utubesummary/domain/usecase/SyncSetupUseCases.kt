package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.DeviceNameProvider
import io.github.utubesummary.domain.provider.IdGenerator
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolder
import io.github.utubesummary.domain.provider.SyncFolderAccess
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.SyncSettings
import io.github.utubesummary.model.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The file the folder check writes and removes again; it never looks like a device's History file. */
internal const val SYNC_CHECK_FILE = "utubesummary-check.txt"

private const val SYNC_CHECK_TEXT = "UTubeSummary sync check"
private const val DEVICE_ID_LENGTH = 12

/**
 * Checks that the folder really works as a sync folder, before anything is stored in it: a test file is
 * written, found in the listing, read back and removed. Some cloud folders accept a write but never show it,
 * so this catches a folder that would fail weeks later.
 */
class CheckSyncFolderUseCase @Inject constructor(
    private val folder: SyncFolder,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): SyncFolderCheck = check(folder)

    /** The same check for another folder (the backup folder). */
    suspend fun check(target: SyncFolder): SyncFolderCheck = withContext(ioDispatcher) {
        try {
            checkFolder(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SyncFolderCheck.Unreachable(e.message.orEmpty())
        } catch (e: SecurityException) {
            SyncFolderCheck.Unreachable(e.message.orEmpty())
        }
    }

    private suspend fun checkFolder(target: SyncFolder): SyncFolderCheck {
        // Listing first: a folder that cannot be listed is not reachable at all.
        target.list()
        try {
            target.write(SYNC_CHECK_FILE, SYNC_CHECK_TEXT)
        } catch (e: IOException) {
            return SyncFolderCheck.CannotWrite
        }
        try {
            if (target.list().none { it.name == SYNC_CHECK_FILE }) return SyncFolderCheck.CannotList
            if (target.read(SYNC_CHECK_FILE) != SYNC_CHECK_TEXT) return SyncFolderCheck.CannotReadBack
        } catch (e: IOException) {
            return SyncFolderCheck.CannotReadBack
        } finally {
            // Best effort: a test file left behind is harmless.
            runCatching { target.delete(SYNC_CHECK_FILE) }
        }
        return SyncFolderCheck.Ok
    }
}

/** What turning sync on (or choosing another folder) led to. */
sealed interface EnableSyncResult {
    /** Sync is on; [outcome] is the result of the first sync. */
    data class Enabled(val outcome: SyncOutcome) : EnableSyncResult

    /** The folder did not pass the check: nothing was changed. */
    data class FolderRejected(val check: SyncFolderCheck) : EnableSyncResult
}

/**
 * Turns History sync on with [folderUri] and the device name, or moves it to another folder. The folder is
 * checked first and nothing stays changed if it fails; if it works, the first sync merges everything the
 * folder already holds into this device and writes this device's file. This device's id is created once.
 */
class EnableSyncUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val folderAccess: SyncFolderAccess,
    private val checkFolder: CheckSyncFolderUseCase,
    private val syncNow: SyncNowUseCase,
    private val deviceNames: DeviceNameProvider,
    private val ids: IdGenerator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(folderUri: String, deviceName: String): EnableSyncResult = withContext(ioDispatcher) {
        val before = preferences.preferencesFlow.first()
        val id = before.syncDeviceId.ifBlank { ids.newId().replace("-", "").take(DEVICE_ID_LENGTH) }
        val name = deviceName.trim().ifBlank { before.syncDeviceName.ifBlank { deviceNames.defaultName() } }

        val check = try {
            folderAccess.grantAccess(folderUri)
            // The folder is read from the stored address, so it is stored (switched off) for the check.
            preferences.setSyncSetup(enabled = false, folderUri = folderUri, deviceId = id, deviceName = name)
            checkFolder()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { restore(before) }
            throw e
        } catch (e: SecurityException) {
            SyncFolderCheck.Unreachable(e.message.orEmpty())
        }

        if (check != SyncFolderCheck.Ok) {
            restore(before)
            return@withContext EnableSyncResult.FolderRejected(check)
        }

        preferences.setSyncSetup(enabled = true, folderUri = folderUri, deviceId = id, deviceName = name)
        val outcome = when (val result = syncNow()) {
            is SyncNowResult.Done -> result.outcome
            SyncNowResult.AlreadyRunning -> SyncOutcome.Failed("A sync is already running.")
            SyncNowResult.NotEnabled -> SyncOutcome.Failed("Sync could not start.")
        }
        EnableSyncResult.Enabled(outcome)
    }

    /** Puts the settings back as they were before the folder was tried. */
    private suspend fun restore(before: UserPreferences) {
        preferences.setSyncSetup(before.syncEnabled, before.syncFolderUri, before.syncDeviceId, before.syncDeviceName)
    }
}

/** What a tap on "Sync now" led to. */
sealed interface SyncNowResult {
    /** Sync is off, nothing was done. */
    data object NotEnabled : SyncNowResult

    /** Another sync is running right now. */
    data object AlreadyRunning : SyncNowResult

    data class Done(val outcome: SyncOutcome) : SyncNowResult
}

/**
 * Runs one sync with the stored folder and device, and stores how it went (time, counts or the error). Only
 * one sync runs at a time in the whole app; a second request while one is running is ignored.
 */
@Singleton
class SyncNowUseCase(
    private val preferences: UserPreferencesRepository,
    private val syncHistory: SyncHistoryUseCase,
    private val snapshots: SnapshotHistoryUseCase,
    private val backup: BackupHistoryUseCase,
    private val clock: Clock,
    /** Runs after every successful sync (the app deletes the saved texts of entries the sync removed). */
    private val afterSync: suspend () -> Unit = {},
) {
    @Inject
    constructor(
        preferences: UserPreferencesRepository,
        syncHistory: SyncHistoryUseCase,
        snapshots: SnapshotHistoryUseCase,
        backup: BackupHistoryUseCase,
        clock: Clock,
        sweepSavedTexts: SweepSavedTextsUseCase,
    ) : this(preferences, syncHistory, snapshots, backup, clock, { sweepSavedTexts() })

    private val running = Mutex()

    suspend operator fun invoke(): SyncNowResult {
        if (!running.tryLock()) return SyncNowResult.AlreadyRunning
        try {
            return runSync()
        } finally {
            running.unlock()
        }
    }

    /**
     * Runs [block] while no other sync can run (Restore uses it); [block] receives a function that syncs
     * inside the same exclusive time. Returns null, without running [block], when a sync is running now.
     */
    suspend fun <T> exclusive(block: suspend (sync: suspend () -> SyncNowResult) -> T): T? {
        if (!running.tryLock()) return null
        try {
            return block { runSync() }
        } finally {
            running.unlock()
        }
    }

    private suspend fun runSync(): SyncNowResult {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.syncEnabled || prefs.syncDeviceId.isBlank()) return SyncNowResult.NotEnabled
        val device = SyncDevice(prefs.syncDeviceId, prefs.syncDeviceName)
        // A cloud folder that does not answer must not hold the single-flight lock for ever.
        val outcome = try {
            withTimeout(SYNC_TIMEOUT_MILLIS) { syncHistory(device) }
        } catch (e: TimeoutCancellationException) {
            SyncOutcome.Failed(SYNC_TIMEOUT_MESSAGE)
        }
        when (outcome) {
            is SyncOutcome.Synced -> {
                preferences.setSyncStatus(clock.nowMillis(), outcome.added, outcome.removed, error = "")
                try {
                    withTimeout(SYNC_TIMEOUT_MILLIS) {
                        // The daily snapshot comes after the sync, so it holds the merged History.
                        snapshots(device)
                        backup(device)
                        afterSync()
                    }
                } catch (e: TimeoutCancellationException) {
                    // Best effort: the snapshot is tried again at the next sync.
                }
            }

            is SyncOutcome.Failed ->
                preferences.setSyncStatus(clock.nowMillis(), added = 0, removed = 0, error = outcome.message)
        }
        return SyncNowResult.Done(outcome)
    }
}

/** A sync that has not finished after this long is given up (the cloud folder does not answer). */
internal const val SYNC_TIMEOUT_MILLIS = 4 * 60_000L

internal const val SYNC_TIMEOUT_MESSAGE = "The cloud folder did not answer in time."

/** Gives this device another name; the file in the folder is rewritten at the next sync. */
class RenameSyncDeviceUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke(name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) preferences.setSyncDeviceName(trimmed)
    }
}

/**
 * Turns sync off. The History on this device and the files in the folder stay as they are; a sync that was
 * waiting to run in the background is dropped.
 */
class DisableSyncUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val trigger: SyncTrigger,
) {
    suspend operator fun invoke() {
        val prefs = preferences.preferencesFlow.first()
        preferences.setSyncSetup(
            enabled = false,
            folderUri = prefs.syncFolderUri,
            deviceId = prefs.syncDeviceId,
            deviceName = prefs.syncDeviceName,
        )
        trigger.onSettingsChanged()
    }
}

/** Lets the automatic syncs run on Wi-Fi only (or on any network). "Sync now" is not affected. */
class SetSyncWifiOnlyUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val trigger: SyncTrigger,
) {
    suspend operator fun invoke(wifiOnly: Boolean) {
        preferences.setSyncWifiOnly(wifiOnly)
        trigger.onSettingsChanged()
    }
}

/** The sync settings as a stream, with the folder shown by its name. */
class GetSyncSettingsUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val folderAccess: SyncFolderAccess,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    operator fun invoke(): Flow<SyncSettings> = preferences.preferencesFlow
        .map { prefs ->
            SyncSettings(
                enabled = prefs.syncEnabled,
                folderName = prefs.syncFolderUri.takeIf { it.isNotBlank() }?.let { folderAccess.folderName(it) },
                folderAccessLost = prefs.syncFolderUri.isNotBlank() && !folderAccess.hasAccess(prefs.syncFolderUri),
                deviceName = prefs.syncDeviceName,
                lastTime = prefs.syncLastTime,
                lastAdded = prefs.syncLastAdded,
                lastRemoved = prefs.syncLastRemoved,
                lastError = prefs.syncLastError,
                wifiOnly = prefs.syncWifiOnly,
                backupEnabled = prefs.syncBackupFolderUri.isNotBlank(),
                backupFolderName = prefs.syncBackupFolderUri.takeIf { it.isNotBlank() }?.let { folderAccess.folderName(it) },
                backupFolderAccessLost = prefs.syncBackupFolderUri.isNotBlank() && !folderAccess.hasAccess(prefs.syncBackupFolderUri),
                backupLastTime = prefs.syncBackupLastTime,
                backupLastError = prefs.syncBackupLastError,
            )
        }
        .flowOn(ioDispatcher)
}
