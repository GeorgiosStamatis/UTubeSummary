package io.github.utubesummary.data.repository

import io.github.utubesummary.data.HistoryQuestionDao
import io.github.utubesummary.data.local.database.entity.toEntity
import io.github.utubesummary.data.local.database.entity.toQuestion
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.model.HistoryQuestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryQuestionRepositoryImpl @Inject constructor(
    private val dao: HistoryQuestionDao,
) : HistoryQuestionRepository {

    override suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion> =
        dao.getByEntryKey(entryKey).map { it.toQuestion() }

    override fun observeCounts(): Flow<Map<String, Int>> =
        dao.observeCounts().map { rows -> rows.associate { it.entryKey to it.count } }

    override suspend fun add(question: HistoryQuestion) = dao.insert(question.toEntity())

    override suspend fun delete(id: String): HistoryQuestion? {
        val existing = dao.getById(id)?.toQuestion() ?: return null
        dao.deleteById(id)
        return existing
    }

    override suspend fun restore(questions: List<HistoryQuestion>) {
        if (questions.isNotEmpty()) dao.insertAll(questions.map { it.toEntity() })
    }

    override suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion> {
        val existing = dao.getByEntryKey(entryKey).map { it.toQuestion() }
        if (existing.isNotEmpty()) dao.deleteByEntryKey(entryKey)
        return existing
    }
}
