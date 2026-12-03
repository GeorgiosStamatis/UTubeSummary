package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.SyncFolderAccess
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.SyncProblem
import io.github.utubesummary.domain.sync.shouldShowSyncProblem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** The sync problem to show on the Home screen, or null while there is none. */
class GetSyncProblemUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val folderAccess: SyncFolderAccess,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    operator fun invoke(): Flow<SyncProblem?> = preferences.preferencesFlow
        .map { prefs ->
            val show = shouldShowSyncProblem(
                enabled = prefs.syncEnabled,
                failures = prefs.syncFailures,
                lastSuccessTime = prefs.syncLastSuccessTime,
                dismissed = prefs.syncNoticeDismissed,
                now = clock.nowMillis(),
            )
            if (!show) {
                null
            } else {
                SyncProblem(
                    failures = prefs.syncFailures,
                    lastSuccessTime = prefs.syncLastSuccessTime,
                    error = prefs.syncLastError,
                    folderAccessLost = prefs.syncFolderUri.isNotBlank() && !folderAccess.hasAccess(prefs.syncFolderUri),
                )
            }
        }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)
}

/** Hides the "sync is not working" card until the next sync ends. */
class DismissSyncProblemUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke() = preferences.setSyncNoticeDismissed(true)
}
