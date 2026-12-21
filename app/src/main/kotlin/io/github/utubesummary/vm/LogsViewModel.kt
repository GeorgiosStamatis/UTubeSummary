package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.R
import io.github.utubesummary.domain.usecase.LogFolderInfo
import io.github.utubesummary.domain.usecase.LogSettingsUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The folder part of the Logs screen (the switches and numbers live in the settings). */
@HiltViewModel
class LogsViewModel @Inject constructor(
    private val logSettings: LogSettingsUseCase,
) : ViewModel() {

    /** True while writing to the folder fails. */
    val problem: StateFlow<Boolean> = logSettings.problem

    private val _folder = MutableStateFlow(LogFolderInfo(name = null, hasAccess = false))
    val folder: StateFlow<LogFolderInfo> = _folder.asStateFlow()

    /** The outcome of an action, as a one-shot message. */
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    /** Reads the name and the access of the folder at [uri] (empty when none is chosen). */
    fun loadFolder(uri: String) {
        viewModelScope.launch { _folder.value = logSettings.folderInfo(uri) }
    }

    fun onFolderChosen(uri: String) {
        viewModelScope.launch {
            logSettings.chooseFolder(uri)
                .onSuccess { _folder.value = logSettings.folderInfo(uri) }
                .onFailure { _messages.tryEmit(R.string.logs_folder_rejected) }
        }
    }

    fun onDeleteFiles() {
        viewModelScope.launch {
            logSettings.deleteFiles()
                .onSuccess { _messages.tryEmit(R.string.logs_deleted) }
                .onFailure { _messages.tryEmit(R.string.logs_delete_failed) }
        }
    }

    fun onNeedFolder() {
        _messages.tryEmit(R.string.logs_need_folder)
    }
}
