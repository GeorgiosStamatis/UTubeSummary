package io.github.utubesummary.domain.repository

import io.github.utubesummary.model.HistoryQuestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The questions kept with the History entries (docs/SAVED_QUESTIONS.md). */
interface HistoryQuestionRepository {
    /** The questions of the entry with this key, oldest first. */
    suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion>

    /** How many questions each entry key has; only keys with questions are listed. */
    fun observeCounts(): Flow<Map<String, Int>>

    /** Keeps [question] (a question with the same id is replaced). */
    suspend fun add(question: HistoryQuestion)

    /** Deletes the question with [id] and returns it (null if there is none), so the deletion can be undone. */
    suspend fun delete(id: String): HistoryQuestion?

    /** Puts questions back that were deleted (Undo). */
    suspend fun restore(questions: List<HistoryQuestion>)

    /** Deletes every question of the entry with this key and returns them, so the deletion can be undone. */
    suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion>
}

/** Keeps nothing; for code that does not take part in keeping questions (and for tests). */
object NoHistoryQuestions : HistoryQuestionRepository {
    override suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion> = emptyList()
    override fun observeCounts(): Flow<Map<String, Int>> = flowOf(emptyMap())
    override suspend fun add(question: HistoryQuestion) = Unit
    override suspend fun delete(id: String): HistoryQuestion? = null
    override suspend fun restore(questions: List<HistoryQuestion>) = Unit
    override suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion> = emptyList()
}
