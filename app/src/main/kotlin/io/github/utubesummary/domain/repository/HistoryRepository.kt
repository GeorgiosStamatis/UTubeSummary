package io.github.utubesummary.domain.repository

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryFilter
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary

interface HistoryRepository {
    fun getSummaries(query: String, filter: HistoryFilter): Flow<PagingData<HistorySummary>>

    /** Pins or unpins an item; pinned items are listed first. The time of the change is kept for syncing. */
    suspend fun setPinned(id: String, pinned: Boolean)
    suspend fun addSummary(summary: HistorySummary)

    /** Writes [summary] as it is, replacing the stored entry with the same id (or adding it). */
    suspend fun replaceSummary(summary: HistorySummary)

    /** Saves all [summaries] at once, as they are (no merging with existing entries). */
    suspend fun addSummaries(summaries: List<HistorySummary>)

    /** The source link of every history entry that has one. */
    suspend fun getAllSourceLinks(): List<String>
    /** Every entry, newest first (for exporting). */
    suspend fun getAllSummaries(): List<HistorySummary>

    /**
     * Calls [action] with every entry, [pageSize] at a time, in the order of their ids, so a big History can be
     * written to a file without holding it all in memory. An entry that is added while this runs may be missed.
     */
    suspend fun forEachSummaryPage(pageSize: Int, action: suspend (List<HistorySummary>) -> Unit)

    /** The entries with these ids (ids that no longer exist are left out). */
    suspend fun getSummariesByIds(ids: List<String>): List<HistorySummary>

    /** Deletes the entry and remembers the deletion, so it reaches the other devices when History is synced. */
    suspend fun deleteSummary(id: String)

    /**
     * Remembers that [result] was removed from [summary] (the entry itself stays), for syncing.
     * Call it after the entry was saved without the result.
     */
    suspend fun recordResultRemoval(summary: HistorySummary, result: HistoryLengthResult)

    /**
     * Remembers deletions that other devices made (when one of them is forgotten), so this device keeps passing
     * them on. For the same entry or summary the newest deletion time is kept.
     */
    suspend fun recordDeletions(deletions: List<HistoryDeletion>)

    /** The remembered deletions of this device. */
    suspend fun getDeletions(): List<HistoryDeletion>

    /** Forgets the deletions made before [olderThan] (milliseconds since 1970). */
    suspend fun pruneDeletions(olderThan: Long)

    /**
     * Writes the outcome of a sync: saves [upserts] as they are and deletes the entries [deleteIds].
     * Unlike [deleteSummary] this remembers no deletion: the deletions came from other devices.
     */
    suspend fun applySyncResult(upserts: List<HistorySummary>, deleteIds: List<String>)

    /**
     * Replaces the History with a restored snapshot: saves [upserts] as they are, remembers [deletions] (so the
     * other devices follow at the next sync) and deletes the entries [deleteIds]. The restored entries are
     * written first, so an interrupted restore never loses data.
     */
    suspend fun restoreHistory(upserts: List<HistorySummary>, deleteIds: List<String>, deletions: List<HistoryDeletion>)
}
