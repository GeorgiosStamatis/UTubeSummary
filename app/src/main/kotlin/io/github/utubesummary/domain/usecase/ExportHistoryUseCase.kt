package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.importer.VideoSummaryBackupWriter
import io.github.utubesummary.domain.importer.videoBackupElement
import io.github.utubesummary.domain.provider.BinaryFileWriter
import io.github.utubesummary.domain.repository.HistoryRepository
import javax.inject.Inject

/** How many entries are read from the database at a time when a file is written. */
internal const val HISTORY_PAGE_SIZE = 200

/** Exports the video summaries of the History to a file the user chose; returns how many. */
interface ExportHistoryUseCase {
    suspend operator fun invoke(uri: String): Result<Int>
}

class ExportHistoryUseCaseImpl @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val writer: BinaryFileWriter,
) : ExportHistoryUseCase {
    override suspend operator fun invoke(uri: String): Result<Int> = runCatching {
        // A first pass finds out whether there is anything to write, so no empty file is made.
        var fitting = 0
        historyRepository.forEachSummaryPage(HISTORY_PAGE_SIZE) { page ->
            fitting += page.count { videoBackupElement(it) != null }
        }
        if (fitting == 0) return@runCatching 0
        writer.open(uri).bufferedWriter(Charsets.UTF_8).use { out ->
            val backup = VideoSummaryBackupWriter(out)
            historyRepository.forEachSummaryPage(HISTORY_PAGE_SIZE) { page -> page.forEach { backup.add(it) } }
            backup.finish()
        }
    }
}
