package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.DatabaseMaintenance
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * What the app tidies at every start, in this order: remembered deletions older than 90 days are forgotten
 * (also when sync is off), saved texts of entries that are gone are deleted, and the database file is
 * compacted when enough of it is free. Each step is best effort: a failure never stops the next step, and
 * everything is tried again at the next start.
 */
class MaintainStorageUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val sweepSavedTexts: SweepSavedTextsUseCase,
    private val databaseMaintenance: DatabaseMaintenance,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    suspend operator fun invoke() = withContext(ioDispatcher) {
        attempt { historyRepository.pruneDeletions(clock.nowMillis() - HISTORY_DELETION_RETENTION_MILLIS) }
        attempt { questionRepository.pruneDeletions(clock.nowMillis() - HISTORY_DELETION_RETENTION_MILLIS) }
        sweepSavedTexts()
        attempt { databaseMaintenance.compactIfWorthIt() }
    }

    private suspend fun attempt(step: suspend () -> Unit) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Tried again at the next start.
        }
    }
}
