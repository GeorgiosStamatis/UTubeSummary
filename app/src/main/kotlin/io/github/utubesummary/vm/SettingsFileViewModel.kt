package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.domain.usecase.ApplySettingsImportUseCase
import io.github.utubesummary.domain.usecase.ClearLlmDebugLogUseCase
import io.github.utubesummary.domain.usecase.ExportSettingsUseCase
import io.github.utubesummary.domain.usecase.ReadSettingsFileUseCase
import io.github.utubesummary.domain.usecase.SaveLlmDebugLogUseCase
import io.github.utubesummary.domain.usecase.SettingsReadFailure
import io.github.utubesummary.domain.usecase.SettingsReadResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Export settings and Import settings (Settings → Data): a settings file without keys and sync state. */
@HiltViewModel
class SettingsFileViewModel @Inject constructor(
    private val exportSettings: ExportSettingsUseCase,
    private val readSettingsFile: ReadSettingsFileUseCase,
    private val applySettingsImport: ApplySettingsImportUseCase,
    private val saveDebugLog: SaveLlmDebugLogUseCase,
    private val clearDebugLog: ClearLlmDebugLogUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow<SettingsFileState>(SettingsFileState.Idle)
    val state: StateFlow<SettingsFileState> = _state

    /** The outcome of an export, as a one-shot message. */
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val messages: SharedFlow<Int> = _messages

    fun export(uri: String) {
        viewModelScope.launch {
            exportSettings(uri)
                .onSuccess { _messages.tryEmit(R.string.settings_export_done) }
                .onFailure { _messages.tryEmit(R.string.settings_export_failed) }
        }
    }

    /** Writes the debug log of the model requests to [uri]. */
    fun saveDebugLog(uri: String) {
        viewModelScope.launch {
            saveDebugLog.invoke(uri).fold(
                onSuccess = { saved -> _messages.tryEmit(if (saved) R.string.debugLogSaved else R.string.debugLogEmpty) },
                onFailure = { _messages.tryEmit(R.string.debugLogSaveFailed) },
            )
        }
    }

    fun clearDebugLog() {
        viewModelScope.launch {
            clearDebugLog.invoke()
            _messages.tryEmit(R.string.debugLogCleared)
        }
    }

    /** Reads the file and asks for the confirmation; nothing is changed yet. */
    fun read(uri: String) {
        if (_state.value is SettingsFileState.Reading || _state.value is SettingsFileState.Applying) return
        _state.value = SettingsFileState.Reading
        viewModelScope.launch {
            _state.value = when (val result = readSettingsFile(uri)) {
                is SettingsReadResult.Ready -> SettingsFileState.Confirm(result.file, result.description)
                is SettingsReadResult.Failed -> SettingsFileState.Failed(result.reason.toFailure())
            }
        }
    }

    /** The user confirmed: applies the file that was read. */
    fun confirm() {
        val confirm = _state.value as? SettingsFileState.Confirm ?: return
        _state.value = SettingsFileState.Applying
        viewModelScope.launch {
            _state.value = applySettingsImport(confirm.file).fold(
                onSuccess = { SettingsFileState.Done(it.providersWithoutKey) },
                onFailure = { SettingsFileState.Failed(SettingsFileFailure.APPLY_FAILED) },
            )
        }
    }

    fun clear() {
        if (_state.value is SettingsFileState.Reading || _state.value is SettingsFileState.Applying) return
        _state.value = SettingsFileState.Idle
    }

    private fun SettingsReadFailure.toFailure() = when (this) {
        SettingsReadFailure.NOT_A_SETTINGS_FILE -> SettingsFileFailure.NOT_A_SETTINGS_FILE
        SettingsReadFailure.TOO_NEW -> SettingsFileFailure.TOO_NEW
        SettingsReadFailure.TOO_LARGE -> SettingsFileFailure.TOO_LARGE
        SettingsReadFailure.EMPTY -> SettingsFileFailure.EMPTY
        SettingsReadFailure.UNREADABLE -> SettingsFileFailure.UNREADABLE
    }
}
