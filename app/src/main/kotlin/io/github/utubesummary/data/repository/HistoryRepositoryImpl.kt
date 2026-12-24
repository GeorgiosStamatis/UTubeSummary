package io.github.utubesummary.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.utubesummary.data.HistoryDao
import io.github.utubesummary.data.local.database.entity.HistoryDeletionEntity
import io.github.utubesummary.data.local.database.entity.HistoryEntity
import io.github.utubesummary.data.local.database.entity.toDeletion
import io.github.utubesummary.data.local.database.entity.toDeletionEntity
import io.github.utubesummary.data.local.database.mapper.toDomain
import io.github.utubesummary.data.local.database.mapper.toEntity
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryFilter
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey
import io.github.utubesummary.model.latestOnly
import io.github.utubesummary.model.normalizeForSearch
import javax.inject.Inject
import javax.inject.Singleton
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.SyncChangeListener
import io.github.utubesummary.domain.provider.NoSyncChangeListener
import io.github.utubesummary.domain.provider.SystemClock

private const val PAGE_SIZE = 20

/** Makes `%`, `_` and `\` in a search text match literally (the DAO query uses `ESCAPE '\'`). */
internal fun escapeLikePattern(text: String): String =
    text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

@Singleton
class HistoryRepositoryImpl @Inject constructor(
    private val historyDao: HistoryDao,
    private val clock: Clock = SystemClock,
    private val changes: SyncChangeListener = NoSyncChangeListener,
) : HistoryRepository {
    @Volatile
    private var isDeduplicated = false
    private val deduplicationMutex = Mutex()

    // Serializes read-merge-write cycles so overlapping saves cannot overwrite each other.
    private val writeMutex = Mutex()

    override fun getSummaries(query: String, filter: HistoryFilter): Flow<PagingData<HistorySummary>> {
        // Profile ids are stored as " id1 id2 "; match whole ids, with LIKE wildcards escaped.
        val profileKey = filter.profileId?.let { " ${escapeLikePattern(it)} " }
        return Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                historyDao.getSummaries(
                    escapeLikePattern(normalizeForSearch(query)), filter.type, profileKey, filter.pinnedOnly, filter.sort.code
                )
            }
        ).flow
            .onStart { ensureDeduplicated() }
            .map { pagingData ->
                pagingData.map { it.toDomain() }
            }
    }

    override suspend fun addSummaries(summaries: List<HistorySummary>) {
        // Putting entries back (Undo, import) cancels the remembered deletion of what they contain.
        summaries.forEach { forgetDeletionsOf(it) }
        historyDao.insertAll(summaries.map { it.toEntity() })
        changes.onHistoryChanged()
    }

    override suspend fun getAllSourceLinks(): List<String> = historyDao.getAllSourceLinks()

    override suspend fun addSummary(summary: HistorySummary) {
        saveSummary(summary)
        changes.onHistoryChanged()
    }

    private suspend fun saveSummary(summary: HistorySummary): Unit = writeMutex.withLock {
        val existingRecords = findExistingRecords(summary)
        if (existingRecords.isNotEmpty()) {
            val primary = existingRecords.first().toDomain()
            val newResult = summary.activeResult ?: HistoryLengthResult(
                length = summary.length,
                summary = summary.summary,
                provider = summary.provider,
                model = summary.model,
                overview = summary.overview,
                keyPoints = summary.keyPoints,
                tags = summary.tags,
            )
            // An entry is one video and keeps one summary: the new one replaces everything it had.
            val updated = primary.copy(
                title = summary.title.ifBlank { primary.title },
                author = summary.author.ifBlank { primary.author },
                length = newResult.length,
                createdOn = clock.nowMillis(),
                lengthResults = mapOf(newResult.length to newResult),
                alternatives = emptyList(),
                pinned = existingRecords.any { it.pinned },
                pinnedAt = existingRecords.maxOf { it.pinnedAt },
            )
            historyDao.insert(updated.toEntity())

            val extraIds = existingRecords.drop(1).map { it.id }
            if (extraIds.isNotEmpty()) {
                historyDao.deleteByIds(extraIds)
            }
        } else {
            historyDao.insert(summary.latestOnly().toEntity())
        }
    }

    override suspend fun getAllSummaries(): List<HistorySummary> =
        historyDao.getAll().map { it.toDomain() }

    override suspend fun forEachSummaryPage(pageSize: Int, action: suspend (List<HistorySummary>) -> Unit) {
        var afterId = ""
        while (true) {
            val page = historyDao.getPageAfter(afterId, pageSize)
            if (page.isEmpty()) return
            action(page.map { it.toDomain() })
            if (page.size < pageSize) return
            afterId = page.last().id
        }
    }

    override suspend fun getSummariesByIds(ids: List<String>): List<HistorySummary> =
        if (ids.isEmpty()) emptyList() else historyDao.getByIds(ids).map { it.toDomain() }

    override suspend fun replaceSummary(summary: HistorySummary) {
        forgetDeletionsOf(summary)
        historyDao.insert(summary.toEntity())
        changes.onHistoryChanged()
    }

    override suspend fun setPinned(id: String, pinned: Boolean) {
        historyDao.setPinned(id, pinned, clock.nowMillis())
        changes.onHistoryChanged()
    }

    override suspend fun deleteSummary(id: String) {
        writeMutex.withLock {
            val entry = historyDao.getByIds(listOf(id)).firstOrNull()
            val key = entry?.let { historyEntryKey(it.sourceLink, it.sourceText) }
            historyDao.deleteById(id)
            if (key != null) {
                historyDao.insertDeletion(HistoryDeletionEntity(entryKey = key, deletedAt = clock.nowMillis()))
            }
        }
        changes.onHistoryChanged()
    }

    override suspend fun recordResultRemoval(summary: HistorySummary, result: HistoryLengthResult) {
        val key = historyEntryKey(summary) ?: return
        writeMutex.withLock {
            historyDao.insertDeletion(
                HistoryDeletionEntity(
                    entryKey = key,
                    variantKey = historyVariantKey(result),
                    deletedAt = clock.nowMillis(),
                )
            )
        }
        changes.onHistoryChanged()
    }

    override suspend fun recordDeletions(deletions: List<HistoryDeletion>) {
        writeMutex.withLock {
            val known = historyDao.getDeletions().associateBy { it.entryKey to it.variantKey }
            deletions
                .filter { deletion -> (known[deletion.entryKey to deletion.variantKey]?.deletedAt ?: Long.MIN_VALUE) < deletion.deletedAt }
                .forEach { historyDao.insertDeletion(it.toDeletionEntity()) }
        }
    }

    override suspend fun getDeletions(): List<HistoryDeletion> = historyDao.getDeletions().map { it.toDeletion() }

    override suspend fun pruneDeletions(olderThan: Long) = historyDao.pruneDeletions(olderThan)

    override suspend fun applySyncResult(upserts: List<HistorySummary>, deleteIds: List<String>): Unit =
        writeMutex.withLock {
            upserts.forEach { historyDao.insert(it.toEntity()) }
            if (deleteIds.isNotEmpty()) historyDao.deleteByIds(deleteIds)
        }

    override suspend fun restoreHistory(
        upserts: List<HistorySummary>,
        deleteIds: List<String>,
        deletions: List<HistoryDeletion>,
    ) {
        writeMutex.withLock {
            upserts.forEach { historyDao.insert(it.toEntity()) }
            deletions.forEach { historyDao.insertDeletion(it.toDeletionEntity()) }
            if (deleteIds.isNotEmpty()) historyDao.deleteByIds(deleteIds)
        }
        changes.onHistoryChanged()
    }

    /** Forgets the remembered deletions of the entry and of every summary that [summary] holds. */
    private suspend fun forgetDeletionsOf(summary: HistorySummary) {
        val key = historyEntryKey(summary) ?: return
        val variants = (summary.lengthResults.values + summary.alternatives).map { historyVariantKey(it) }
        historyDao.deleteDeletions(key, listOf("") + variants)
    }

    /** The entries of the same video or page, whatever the form of the link (see [historyEntryKey]). */
    private suspend fun findExistingRecords(summary: HistorySummary): List<HistoryEntity> {
        val key = historyEntryKey(summary)
        val link = summary.sourceLink?.trim()
        if (!link.isNullOrBlank()) {
            val sameLink = historyDao.getAllBySourceLink(link)
            // The same video or page under another form of its link: compare the canonical key of every stored link.
            val sameKeyIds = historyDao.getAllLinks().filter { historyEntryKey(it.sourceLink, null) == key }.map { it.id }
            val sameKey = if (sameKeyIds.isEmpty()) emptyList() else historyDao.getByIds(sameKeyIds)
            val records = (sameLink + sameKey).distinctBy { it.id }.sortedByDescending { it.createdOn }
            if (records.isNotEmpty()) return records
        }
        val text = summary.sourceText?.trim()
        if (!text.isNullOrBlank()) {
            val records = historyDao.getAllBySourceText(text)
            if (records.isNotEmpty()) return records
        }
        return emptyList()
    }

    /**
     * Rows from before profile filtering have no variant keys, rows from before 0.4.0 no search text: fills them in, once per session. (Joining
     * the entries of one video is done by `CollapseHistoryUseCase`, once, and by [saveSummary].)
     */
    private suspend fun ensureDeduplicated() {
        if (isDeduplicated) return
        deduplicationMutex.withLock {
            if (isDeduplicated) return
            val result = runCatching { writeMutex.withLock {
                // Rows from before profile filtering have no variant keys, rows from before 0.4.0 no search text, rows from before 0.12.0 no entry key: fill them in.
                historyDao.getAll().filter {
                    it.variantKeys.isEmpty() || it.searchText.isEmpty() ||
                        (it.entryKey == null && historyEntryKey(it.sourceLink, it.sourceText) != null)
                }.forEach {
                    historyDao.insert(it.toDomain().toEntity())
                }
            } }
            // A failed pass is retried the next time the history is opened.
            if (result.isSuccess) isDeduplicated = true
        }
    }
}
