package io.github.utubesummary.domain.repository

import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.QuestionDeletion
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

    /** Every kept question, ordered by entry key, time and id (for syncing). */
    suspend fun getAll(): List<HistoryQuestion>

    /** The remembered deletions of single questions (for syncing). */
    suspend fun getDeletions(): List<QuestionDeletion>

    /**
     * Writes the outcome of a sync or a restore: saves [upserts] as they are, deletes the questions [deleteIds] and
     * remembers [deletions]. Unlike [delete] it tells nobody that something changed (the sync is running anyway).
     */
    suspend fun applySync(upserts: List<HistoryQuestion>, deleteIds: List<String>, deletions: List<QuestionDeletion>)

    /** Remembers deletions that other devices made (when one of them is forgotten); the newest time per question is kept. */
    suspend fun recordDeletions(deletions: List<QuestionDeletion>)

    /** Forgets the deletions made before [olderThan] (milliseconds since 1970). */
    suspend fun pruneDeletions(olderThan: Long)

    /** Deletes the question with [id], remembers the deletion for syncing and returns the question (null if there is none), so the deletion can be undone. */
    suspend fun delete(id: String): HistoryQuestion?

    /** Puts questions back that were deleted (Undo); their remembered deletions are forgotten. */
    suspend fun restore(questions: List<HistoryQuestion>)

    /** Deletes every question of the entry with this key and returns them, so the deletion can be undone. Remembers nothing: the deletion of the entry covers them. */
    suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion>
}

/** Keeps nothing; for code that does not take part in keeping questions (and for tests). */
object NoHistoryQuestions : HistoryQuestionRepository {
    override suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion> = emptyList()
    override fun observeCounts(): Flow<Map<String, Int>> = flowOf(emptyMap())
    override suspend fun getAll(): List<HistoryQuestion> = emptyList()
    override suspend fun getDeletions(): List<QuestionDeletion> = emptyList()
    override suspend fun applySync(upserts: List<HistoryQuestion>, deleteIds: List<String>, deletions: List<QuestionDeletion>) = Unit
    override suspend fun recordDeletions(deletions: List<QuestionDeletion>) = Unit
    override suspend fun pruneDeletions(olderThan: Long) = Unit
    override suspend fun add(question: HistoryQuestion) = Unit
    override suspend fun delete(id: String): HistoryQuestion? = null
    override suspend fun restore(questions: List<HistoryQuestion>) = Unit
    override suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion> = emptyList()
}
