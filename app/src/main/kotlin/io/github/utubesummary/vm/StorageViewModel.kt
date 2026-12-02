package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.ClearImageCacheUseCase
import io.github.utubesummary.domain.usecase.GetStorageUsageUseCase
import io.github.utubesummary.model.StorageUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StorageUiState(
    val usage: StorageUsage = StorageUsage(),
    /** The image cache was just cleared. */
    val imagesCleared: Boolean = false,
)

@HiltViewModel
class StorageViewModel @Inject constructor(
    private val getUsage: GetStorageUsageUseCase,
    private val clearImageCache: ClearImageCacheUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val usage = getUsage()
            _uiState.update { it.copy(usage = usage) }
        }
    }

    fun onClearImages() {
        viewModelScope.launch {
            clearImageCache()
            val usage = getUsage()
            _uiState.update { it.copy(usage = usage, imagesCleared = true) }
        }
    }

    fun onImagesClearedShown() {
        _uiState.update { it.copy(imagesCleared = false) }
    }
}
