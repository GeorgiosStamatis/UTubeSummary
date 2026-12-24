package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.model.HistorySummary
import javax.inject.Inject

class RestoreHistorySummaryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    /** Puts several deleted entries back exactly as they were, with the questions they carry. */
    suspend operator fun invoke(summaries: List<HistorySummary>) {
        historyRepository.addSummaries(summaries)
        questionRepository.restore(summaries.flatMap { it.questions })
    }

    /** Puts the deleted entry back exactly as it was (same id and date, no merging), with its questions. */
    suspend operator fun invoke(summary: HistorySummary) {
        invoke(listOf(summary))
    }
}
