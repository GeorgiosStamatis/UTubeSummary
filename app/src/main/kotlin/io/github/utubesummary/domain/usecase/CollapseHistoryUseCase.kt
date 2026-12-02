package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.sync.mergeHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Cleans the History once: the entries of the same video (whatever the form of its link) become one entry, and
 * every entry keeps only its newest summary. It uses the merge of the sync, without other devices and without
 * deletions, so nothing is recorded as deleted and the other devices are not told anything. Nothing happens
 * the next times (the flag is stored), and a failed run is tried again at the next start.
 */
class CollapseHistoryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val preferences: UserPreferencesRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): Unit = withContext(ioDispatcher) {
        try {
            if (preferences.preferencesFlow.first().historyLatestOnly) return@withContext
            val merge = mergeHistory(
                local = historyRepository.getAllSummaries(),
                remotes = emptyList(),
                deletions = emptyList(),
            )
            if (merge.upserts.isNotEmpty() || merge.deleteIds.isNotEmpty()) {
                historyRepository.applySyncResult(merge.upserts, merge.deleteIds)
            }
            preferences.setHistoryLatestOnly(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Tried again at the next start.
        }
    }
}
