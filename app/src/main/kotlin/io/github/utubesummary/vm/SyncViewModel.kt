package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.DisableSyncUseCase
import io.github.utubesummary.domain.usecase.EnableSyncResult
import io.github.utubesummary.domain.usecase.EnableSyncUseCase
import io.github.utubesummary.domain.usecase.GetSyncSettingsUseCase
import io.github.utubesummary.domain.usecase.RenameSyncDeviceUseCase
import io.github.utubesummary.domain.usecase.SetSyncWifiOnlyUseCase
import io.github.utubesummary.domain.usecase.SyncNowResult
import io.github.utubesummary.domain.usecase.SyncNowUseCase
import io.github.utubesummary.model.SyncFolderCheck
import io.github.utubesummary.model.SyncNotice
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.SyncSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the sync screen shows about the last thing the user started. */
sealed interface SyncResultView {
    data class Synced(val added: Int, val removed: Int, val notices: List<SyncNotice>) : SyncResultView

    data class Failed(val message: String) : SyncResultView

    /** The chosen folder did not pass the check; sync stayed as it was. */
    data class FolderRejected(val check: SyncFolderCheck) : SyncResultView
}

data class SyncUiState(
    val settings: SyncSettings = SyncSettings(),
    /** A check or a sync is running. */
    val working: Boolean = false,
    val result: SyncResultView? = null,
)

@HiltViewModel
class SyncViewModel @Inject constructor(
    getSyncSettings: GetSyncSettingsUseCase,
    private val enableSync: EnableSyncUseCase,
    private val syncNow: SyncNowUseCase,
    private val renameDevice: RenameSyncDeviceUseCase,
    private val disableSync: DisableSyncUseCase,
    private val setWifiOnly: SetSyncWifiOnlyUseCase,
) : ViewModel() {

    private val working = MutableStateFlow(false)
    private val result = MutableStateFlow<SyncResultView?>(null)

    val uiState: StateFlow<SyncUiState> = combine(getSyncSettings(), working, result) { settings, isWorking, view ->
        SyncUiState(settings = settings, working = isWorking, result = view)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SyncUiState(),
    )

    /** The user picked a folder: check it, turn sync on (or move it) and run the first sync. */
    fun onFolderChosen(folderUri: String, deviceName: String) {
        perform {
            when (val enabled = enableSync(folderUri, deviceName)) {
                is EnableSyncResult.Enabled -> enabled.outcome.toView()
                is EnableSyncResult.FolderRejected -> SyncResultView.FolderRejected(enabled.check)
            }
        }
    }

    fun onSyncNow() {
        perform {
            when (val done = syncNow()) {
                is SyncNowResult.Done -> done.outcome.toView()
                SyncNowResult.AlreadyRunning, SyncNowResult.NotEnabled -> null
            }
        }
    }

    fun onRename(name: String) {
        viewModelScope.launch { renameDevice(name) }
    }

    fun onWifiOnlyChanged(wifiOnly: Boolean) {
        viewModelScope.launch { setWifiOnly(wifiOnly) }
    }

    fun onTurnOff() {
        viewModelScope.launch {
            disableSync()
            result.value = null
        }
    }

    fun onResultShown() {
        result.value = null
    }

    /** Runs [block] with the screen marked busy; one thing at a time. */
    private fun perform(block: suspend () -> SyncResultView?) {
        if (working.value) return
        working.value = true
        result.value = null
        viewModelScope.launch {
            try {
                result.value = block()
            } finally {
                working.value = false
            }
        }
    }

    private fun SyncOutcome.toView(): SyncResultView = when (this) {
        is SyncOutcome.Synced -> SyncResultView.Synced(added, removed, notices)
        is SyncOutcome.Failed -> SyncResultView.Failed(message)
    }
}
