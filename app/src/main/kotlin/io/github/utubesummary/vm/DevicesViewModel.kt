package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.ForgetDeviceResult
import io.github.utubesummary.domain.usecase.ForgetSyncDeviceUseCase
import io.github.utubesummary.domain.usecase.ListSyncDevicesUseCase
import io.github.utubesummary.domain.usecase.SyncDevicesResult
import io.github.utubesummary.model.SyncDeviceInfo
import io.github.utubesummary.model.SyncOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the Other devices screen says about the last thing the user did. */
sealed interface DevicesResultView {
    /** The file is deleted; [syncFailure] is set when the sync that followed did not work. */
    data class Forgotten(val syncFailure: String?) : DevicesResultView

    data object SyncRunning : DevicesResultView

    data object SyncOff : DevicesResultView

    data class Failed(val message: String) : DevicesResultView
}

data class DevicesUiState(
    val loading: Boolean = true,
    val devices: List<SyncDeviceInfo> = emptyList(),
    /** Why the list could not be read. */
    val error: String? = null,
    val working: Boolean = false,
    /** The device the user wants to forget, waiting for the confirmation. */
    val pending: SyncDeviceInfo? = null,
    val result: DevicesResultView? = null,
)

@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val listDevices: ListSyncDevicesUseCase,
    private val forgetDevice: ForgetSyncDeviceUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState())
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val listed = listDevices()) {
                is SyncDevicesResult.Loaded -> _uiState.update { it.copy(loading = false, devices = listed.devices) }
                is SyncDevicesResult.Failed ->
                    _uiState.update { it.copy(loading = false, devices = emptyList(), error = listed.message) }
            }
        }
    }

    fun onForgetRequested(device: SyncDeviceInfo) {
        if (_uiState.value.working) return
        _uiState.update { it.copy(pending = device, result = null) }
    }

    fun onForgetCancelled() {
        _uiState.update { it.copy(pending = null) }
    }

    fun onForgetConfirmed() {
        val pending = _uiState.value.pending ?: return
        if (_uiState.value.working) return
        _uiState.update { it.copy(pending = null, working = true, result = null) }
        viewModelScope.launch {
            val view = when (val forgotten = forgetDevice(pending.fileName)) {
                is ForgetDeviceResult.Forgotten -> DevicesResultView.Forgotten(
                    syncFailure = (forgotten.syncOutcome as? SyncOutcome.Failed)?.message,
                )

                ForgetDeviceResult.Busy -> DevicesResultView.SyncRunning
                ForgetDeviceResult.NotEnabled -> DevicesResultView.SyncOff
                ForgetDeviceResult.OwnDevice -> DevicesResultView.Failed("This is the file of this device.")
                is ForgetDeviceResult.Failed -> DevicesResultView.Failed(forgotten.message)
            }
            _uiState.update { it.copy(working = false, result = view) }
            reload()
        }
    }

    fun onResultShown() {
        _uiState.update { it.copy(result = null) }
    }
}
