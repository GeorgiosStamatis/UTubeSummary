package io.github.utubesummary.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import io.github.utubesummary.data.local.database.entity.HistoryQuestionEntity
import io.github.utubesummary.data.local.database.entity.QuestionCountRow
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryQuestionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(question: HistoryQuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(questions: List<HistoryQuestionEntity>)

    /** The questions of an entry, oldest first. */
    @Query("SELECT * FROM history_questions WHERE entryKey = :entryKey ORDER BY askedAt, id")
    suspend fun getByEntryKey(entryKey: String): List<HistoryQuestionEntity>

    @Query("SELECT * FROM history_questions WHERE id = :id")
    suspend fun getById(id: String): HistoryQuestionEntity?

    @Query("DELETE FROM history_questions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM history_questions WHERE entryKey = :entryKey")
    suspend fun deleteByEntryKey(entryKey: String)

    @Query("SELECT entryKey, COUNT(*) AS count FROM history_questions GROUP BY entryKey")
    fun observeCounts(): Flow<List<QuestionCountRow>>
}
