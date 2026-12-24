package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.NoSourceTextArchive
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.domain.repository.NoHistoryQuestions
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.historyEntryKey
import javax.inject.Inject

/**
 * Deletes several History entries at once and the texts saved for them, and returns the entries, so the
 * deletion can be undone (an undone entry fetches its text again at the next question).
 */
class DeleteHistorySummariesUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val sourceTextArchive: SourceTextArchive = NoSourceTextArchive,
    private val questionRepository: HistoryQuestionRepository = NoHistoryQuestions,
) {
    /**
     * The deleted entries; each carries its questions ([HistorySummary.questions]), which are deleted with it, so
     * putting the entries back also puts the questions back.
     */
    suspend operator fun invoke(ids: Collection<String>): List<HistorySummary> {
        val entries = historyRepository.getSummariesByIds(ids.toList())
        entries.forEach { historyRepository.deleteSummary(it.id) }
        entries.mapNotNull { historyEntryKey(it) }.forEach { key -> runCatching { sourceTextArchive.delete(key) } }
        return entries.map { entry ->
            val questions = historyEntryKey(entry)?.let { questionRepository.deleteOfEntry(it) }.orEmpty()
            entry.copy(questions = questions)
        }
    }
}
