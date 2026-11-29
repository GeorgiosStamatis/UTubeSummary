package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.GetSyncSettingsUseCase
import io.github.utubesummary.domain.usecase.ListSnapshotsUseCase
import io.github.utubesummary.domain.usecase.ReadSnapshotUseCase
import io.github.utubesummary.domain.usecase.RestoreResult
import io.github.utubesummary.domain.usecase.RestoreSnapshotUseCase
import io.github.utubesummary.domain.usecase.SnapshotListResult
import io.github.utubesummary.domain.usecase.SnapshotReadResult
import io.github.utubesummary.model.SnapshotInfo
import io.github.utubesummary.model.SnapshotSource
import io.github.utubesummary.model.SyncFile
import io.github.utubesummary.model.SyncOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A snapshot the user chose and that waits for the confirmation. */
data class SnapshotPreview(val info: SnapshotInfo, val snapshot: SyncFile) {
    val entryCount: Int get() = snapshot.entries.size
    val deviceName: String get() = snapshot.deviceName
}

/** What the Snapshots screen says about the last thing the user did. */
sealed interface SnapshotsResultView {
    /** The History equals the snapshot; [syncFailure] is set when the sync that followed did not work. */
    data class Restored(val entries: Int, val syncFailure: String?) : SnapshotsResultView

    data class RestoreFailed(val message: String) : SnapshotsResultView

    data object SyncRunning : SnapshotsResultView

    data object SyncOff : SnapshotsResultView

    data object TooNew : SnapshotsResultView

    data object Invalid : SnapshotsResultView

    data class ReadFailed(val message: String) : SnapshotsResultView
}

data class SnapshotsUiState(
    val loading: Boolean = true,
    val snapshots: List<SnapshotInfo> = emptyList(),
    /** Why the list could not be read. */
    val error: String? = null,
    /** A backup folder is set; its snapshots are listed apart. */
    val backupEnabled: Boolean = false,
    val backupSnapshots: List<SnapshotInfo> = emptyList(),
    /** Why the backup folder could not be read. */
    val backupError: String? = null,
    /** A snapshot is being read or restored. */
    val working: Boolean = false,
    val pending: SnapshotPreview? = null,
    val result: SnapshotsResultView? = null,
)

@HiltViewModel
class SnapshotsViewModel @Inject constructor(
    private val getSyncSettings: GetSyncSettingsUseCase,
    private val listSnapshots: ListSnapshotsUseCase,
    private val readSnapshot: ReadSnapshotUseCase,
    private val restoreSnapshot: RestoreSnapshotUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SnapshotsUiState())
    val uiState: StateFlow<SnapshotsUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val backupEnabled = getSyncSettings().first().backupEnabled
            when (val listed = listSnapshots(SnapshotSource.Sync)) {
                is SnapshotListResult.Loaded ->
                    _uiState.update { it.copy(snapshots = listed.snapshots) }

                is SnapshotListResult.Failed ->
                    _uiState.update { it.copy(snapshots = emptyList(), error = listed.message) }
            }
            val backup = if (backupEnabled) listSnapshots(SnapshotSource.Backup) else null
            _uiState.update {
                it.copy(
                    loading = false,
                    backupEnabled = backupEnabled,
                    backupSnapshots = (backup as? SnapshotListResult.Loaded)?.snapshots.orEmpty(),
                    backupError = (backup as? SnapshotListResult.Failed)?.message,
                )
            }
        }
    }

    /** The user tapped a snapshot: read it, then ask for the confirmation. */
    fun onSnapshotChosen(info: SnapshotInfo) {
        if (_uiState.value.working) return
        _uiState.update { it.copy(working = true, result = null) }
        viewModelScope.launch {
            val view: SnapshotsResultView? = when (val read = readSnapshot(info.fileName, info.source)) {
                is SnapshotReadResult.Ready -> {
                    _uiState.update { it.copy(pending = SnapshotPreview(info, read.snapshot)) }
                    null
                }

                is SnapshotReadResult.TooNew -> SnapshotsResultView.TooNew
                SnapshotReadResult.Invalid -> SnapshotsResultView.Invalid
                is SnapshotReadResult.Failed -> SnapshotsResultView.ReadFailed(read.message)
            }
            _uiState.update { it.copy(working = false, result = view) }
        }
    }

    fun onRestoreCancelled() {
        _uiState.update { it.copy(pending = null) }
    }

    fun onRestoreConfirmed() {
        val pending = _uiState.value.pending ?: return
        if (_uiState.value.working) return
        _uiState.update { it.copy(pending = null, working = true, result = null) }
        viewModelScope.launch {
            val view = when (val restored = restoreSnapshot(pending.snapshot)) {
                is RestoreResult.Restored -> SnapshotsResultView.Restored(
                    entries = restored.entries,
                    syncFailure = (restored.syncOutcome as? SyncOutcome.Failed)?.message,
                )

                RestoreResult.Busy -> SnapshotsResultView.SyncRunning
                RestoreResult.NotEnabled -> SnapshotsResultView.SyncOff
                is RestoreResult.Failed -> SnapshotsResultView.RestoreFailed(restored.message)
            }
            _uiState.update { it.copy(working = false, result = view) }
            // The copy before the restore, and today's snapshot, may be new.
            reload()
        }
    }

    fun onResultShown() {
        _uiState.update { it.copy(result = null) }
    }
}
