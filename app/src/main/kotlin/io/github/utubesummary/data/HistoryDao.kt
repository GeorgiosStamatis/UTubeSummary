package io.github.utubesummary.data

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import io.github.utubesummary.data.local.database.entity.HistoryDeletionEntity
import io.github.utubesummary.data.local.database.entity.HistoryEntity
import io.github.utubesummary.model.SummaryType

@Dao
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
interface HistoryDao {
    @Query(
        """
         SELECT * FROM history 
         WHERE (:type IS NULL OR type = :type) 
         AND (:profileKey IS NULL OR variantKeys LIKE '%' || :profileKey || '%' ESCAPE '\')
         AND (:pinnedOnly = 0 OR pinned = 1)
         AND (:query = '' OR searchText LIKE '%' || :query || '%' ESCAPE '\'
              OR entryKey IN (SELECT entryKey FROM history_questions
                              WHERE searchText LIKE '%' || :query || '%' ESCAPE '\'))
         ORDER BY pinned DESC,
                  (CASE WHEN :sort = 1 THEN title END) COLLATE NOCASE ASC,
                  (CASE WHEN :sort = 2 THEN createdOn END) ASC,
                  createdOn DESC
    """
    )
    fun getSummaries(
        query: String,
        type: SummaryType?,
        profileKey: String?,
        pinnedOnly: Boolean,
        sort: Int,
    ): PagingSource<Int, HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(summaries: List<HistoryEntity>)

    @Query("SELECT * FROM history WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<HistoryEntity>

    @Query("SELECT sourceLink FROM history WHERE sourceLink IS NOT NULL")
    suspend fun getAllSourceLinks(): List<String>

    @Query("SELECT * FROM history WHERE sourceLink = :link ORDER BY createdOn DESC")
    suspend fun getAllBySourceLink(link: String): List<HistoryEntity>

    /** Every entry's id and link, to find the entries of one page whatever the form of its link. */
    @Query("SELECT id, sourceLink FROM history WHERE sourceLink IS NOT NULL")
    suspend fun getAllLinks(): List<HistoryLinkRow>

    @Query("SELECT * FROM history WHERE sourceText = :text ORDER BY createdOn DESC")
    suspend fun getAllBySourceText(text: String): List<HistoryEntity>

    /** The next [limit] entries after the entry with id [afterId], in the order of their ids ("" starts from the first). */
    @Query("SELECT * FROM history WHERE id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getPageAfter(afterId: String, limit: Int): List<HistoryEntity>

    @Query("SELECT * FROM history ORDER BY createdOn DESC")
    suspend fun getAll(): List<HistoryEntity>

    @Query("UPDATE history SET pinned = :pinned, pinnedAt = :pinnedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, pinnedAt: Long)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM history WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    // Remembered deletions, for syncing History between devices.

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeletion(deletion: HistoryDeletionEntity)

    @Query("SELECT * FROM history_deletions")
    suspend fun getDeletions(): List<HistoryDeletionEntity>

    @Query("DELETE FROM history_deletions WHERE entryKey = :entryKey AND variantKey IN (:variantKeys)")
    suspend fun deleteDeletions(entryKey: String, variantKeys: List<String>)

    @Query("DELETE FROM history_deletions WHERE deletedAt < :cutoff")
    suspend fun pruneDeletions(cutoff: Long)
}