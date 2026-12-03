package io.github.utubesummary.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.utubesummary.domain.sync.SyncProblem
import io.github.utubesummary.domain.usecase.DismissSyncProblemUseCase
import io.github.utubesummary.domain.usecase.GetSyncProblemUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "Sync is not working" card of the Home screen. */
@HiltViewModel
class SyncProblemViewModel @Inject constructor(
    getSyncProblem: GetSyncProblemUseCase,
    private val dismissSyncProblem: DismissSyncProblemUseCase,
) : ViewModel() {

    /** The problem to show, or null. */
    val problem: StateFlow<SyncProblem?> =
        getSyncProblem().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismiss() {
        viewModelScope.launch { dismissSyncProblem() }
    }
}
