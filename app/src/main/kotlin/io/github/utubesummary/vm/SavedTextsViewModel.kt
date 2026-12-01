package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.usecase.ClearSavedTextsUseCase
import io.github.utubesummary.domain.usecase.GetKeepSourceTextUseCase
import io.github.utubesummary.domain.usecase.GetSavedTextsUsageUseCase
import io.github.utubesummary.domain.usecase.SetKeepSourceTextUseCase
import io.github.utubesummary.model.SavedTextsUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SavedTextsUiState(
    /** The text of summaries is saved for questions about History entries. */
    val keep: Boolean = true,
    val usage: SavedTextsUsage = SavedTextsUsage(),
    /** The saved texts were just cleared. */
    val cleared: Boolean = false,
)

@HiltViewModel
class SavedTextsViewModel @Inject constructor(
    getKeepSourceText: GetKeepSourceTextUseCase,
    private val setKeepSourceText: SetKeepSourceTextUseCase,
    private val getUsage: GetSavedTextsUsageUseCase,
    private val clearTexts: ClearSavedTextsUseCase,
) : ViewModel() {

    private val usage = MutableStateFlow(SavedTextsUsage())
    private val cleared = MutableStateFlow(false)

    val uiState: StateFlow<SavedTextsUiState> = combine(getKeepSourceText(), usage, cleared) { keep, used, wasCleared ->
        SavedTextsUiState(keep = keep, usage = used, cleared = wasCleared)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SavedTextsUiState(),
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { usage.value = getUsage() }
    }

    fun onKeepChanged(keep: Boolean) {
        viewModelScope.launch { setKeepSourceText(keep) }
    }

    fun onClear() {
        viewModelScope.launch {
            clearTexts()
            usage.value = getUsage()
            cleared.value = true
        }
    }

    fun onClearedShown() {
        cleared.value = false
    }
}
