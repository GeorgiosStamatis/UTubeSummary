package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.NoSourceTextArchive
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.model.historyEntryKey
import javax.inject.Inject

/** Deletes a History entry and the text saved for it. */
class DeleteHistorySummaryUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val sourceTextArchive: SourceTextArchive = NoSourceTextArchive,
) {
    suspend operator fun invoke(id: String) {
        val key = historyRepository.getSummariesByIds(listOf(id)).firstOrNull()?.let { historyEntryKey(it) }
        historyRepository.deleteSummary(id)
        key?.let { runCatching { sourceTextArchive.delete(it) } }
    }
}
