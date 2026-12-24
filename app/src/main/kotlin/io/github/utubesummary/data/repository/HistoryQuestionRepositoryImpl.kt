package io.github.utubesummary.data.repository

import io.github.utubesummary.data.HistoryQuestionDao
import io.github.utubesummary.data.local.database.entity.toDeletionEntity
import io.github.utubesummary.data.local.database.entity.toEntity
import io.github.utubesummary.data.local.database.entity.toQuestion
import io.github.utubesummary.data.local.database.entity.toQuestionDeletion
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.NoSyncChangeListener
import io.github.utubesummary.domain.provider.SyncChangeListener
import io.github.utubesummary.domain.provider.SystemClock
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.QuestionDeletion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryQuestionRepositoryImpl @Inject constructor(
    private val dao: HistoryQuestionDao,
    private val clock: Clock = SystemClock,
    private val changes: SyncChangeListener = NoSyncChangeListener,
) : HistoryQuestionRepository {

    // Serializes the steps of one change (a question and its deletion record) against a sync.
    private val writeMutex = Mutex()

    override suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion> =
        dao.getByEntryKey(entryKey).map { it.toQuestion() }

    override fun observeCounts(): Flow<Map<String, Int>> =
        dao.observeCounts().map { rows -> rows.associate { it.entryKey to it.count } }

    override suspend fun getAll(): List<HistoryQuestion> = dao.getAll().map { it.toQuestion() }

    override suspend fun getDeletions(): List<QuestionDeletion> = dao.getDeletions().map { it.toQuestionDeletion() }

    override suspend fun applySync(
        upserts: List<HistoryQuestion>,
        deleteIds: List<String>,
        deletions: List<QuestionDeletion>,
    ) = writeMutex.withLock {
        if (upserts.isNotEmpty()) dao.insertAll(upserts.map { it.toEntity() })
        deletions.forEach { dao.insertDeletion(it.toDeletionEntity()) }
        if (deleteIds.isNotEmpty()) dao.deleteByIds(deleteIds)
    }

    override suspend fun recordDeletions(deletions: List<QuestionDeletion>) {
        writeMutex.withLock {
            val known = dao.getDeletions().associateBy { it.id }
            deletions
                .filter { (known[it.id]?.deletedAt ?: Long.MIN_VALUE) < it.deletedAt }
                .forEach { dao.insertDeletion(it.toDeletionEntity()) }
        }
    }

    override suspend fun pruneDeletions(olderThan: Long) = dao.pruneDeletions(olderThan)

    override suspend fun add(question: HistoryQuestion) {
        writeMutex.withLock { dao.insert(question.toEntity()) }
        changes.onHistoryChanged()
    }

    override suspend fun delete(id: String): HistoryQuestion? {
        val existing = writeMutex.withLock {
            val found = dao.getById(id)?.toQuestion() ?: return@withLock null
            dao.deleteById(id)
            dao.insertDeletion(QuestionDeletion(id, found.entryKey, clock.nowMillis()).toDeletionEntity())
            found
        }
        if (existing != null) changes.onHistoryChanged()
        return existing
    }

    override suspend fun restore(questions: List<HistoryQuestion>) {
        if (questions.isEmpty()) return
        writeMutex.withLock {
            dao.insertAll(questions.map { it.toEntity() })
            dao.deleteDeletions(questions.map { it.id })
        }
        changes.onHistoryChanged()
    }

    override suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion> {
        val existing = writeMutex.withLock {
            dao.getByEntryKey(entryKey).map { it.toQuestion() }.also { if (it.isNotEmpty()) dao.deleteByEntryKey(entryKey) }
        }
        return existing
    }
}
