package io.github.utubesummary.testutil

import androidx.paging.PagingData
import io.github.utubesummary.domain.repository.AIProviderConfigRepository
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.HistoryRepository
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryFilter
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.QuestionDeletion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import io.github.utubesummary.util.SecureStorageException

/** Provider settings held in memory. */
class FakeProviderConfigRepository(initial: Map<String, ProviderConfig> = emptyMap()) : AIProviderConfigRepository {
    val configs = MutableStateFlow(initial)

    /** Makes [saveConfig] fail like a broken secure storage would. */
    var failSave = false

    override val providerConfigsFlow: Flow<Map<String, ProviderConfig>> = configs

    override fun getConfigFlow(provider: String): Flow<ProviderConfig?> = configs.map { it[provider] }

    override suspend fun getConfig(provider: String): ProviderConfig? = configs.value[provider]

    override suspend fun saveConfig(provider: String, config: ProviderConfig) {
        if (failSave) throw SecureStorageException("Encryption failed")
        configs.value += (provider to config)
    }

    override suspend fun updateApiKey(provider: String, apiKey: String) {
        saveConfig(provider, (getConfig(provider) ?: ProviderConfig()).copy(apiKey = apiKey))
    }

    override suspend fun updateBaseUrl(provider: String, baseUrl: String) {
        saveConfig(provider, (getConfig(provider) ?: ProviderConfig()).copy(baseUrl = baseUrl))
    }

    override suspend fun updateModel(provider: String, model: String) {
        saveConfig(provider, (getConfig(provider) ?: ProviderConfig()).copy(activeModel = model))
    }
}

/** History held in memory with the behaviour of the real store: saving an id replaces the old entry. */
class FakeHistoryRepository : HistoryRepository {
    val items = mutableListOf<HistorySummary>()

    /** The entries saved so far (same list as [items]). */
    val added: MutableList<HistorySummary> get() = items

    /** Ids passed to [deleteSummary], in call order. */
    val deleted = mutableListOf<String>()

    /** Calls of [setPinned], in call order, and the last value per id. */
    val pinCalls = mutableListOf<Pair<String, Boolean>>()
    val pinned = mutableMapOf<String, Boolean>()

    /** The arguments of the last [getSummaries] call. */
    var lastQuery: String? = null
    var lastFilter: HistoryFilter? = null

    override fun getSummaries(query: String, filter: HistoryFilter): Flow<PagingData<HistorySummary>> {
        lastQuery = query
        lastFilter = filter
        return emptyFlow()
    }

    /** The time the fake uses for pin changes and deletions. */
    var nowMillis = 0L

    /** The deletions remembered for syncing, like the real store does. */
    val deletions = mutableListOf<HistoryDeletion>()

    override suspend fun setPinned(id: String, pinned: Boolean) {
        pinCalls += id to pinned
        this.pinned[id] = pinned
        items.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { index ->
            items[index] = items[index].copy(pinned = pinned, pinnedAt = nowMillis)
        }
    }

    override suspend fun addSummary(summary: HistorySummary) {
        items.removeAll { it.id == summary.id }
        items.add(summary)
    }

    override suspend fun replaceSummary(summary: HistorySummary) {
        forgetDeletionsOf(summary)
        addSummary(summary)
    }

    override suspend fun addSummaries(summaries: List<HistorySummary>) {
        summaries.forEach { forgetDeletionsOf(it) }
        items.addAll(summaries)
    }

    private fun forgetDeletionsOf(summary: HistorySummary) {
        val key = historyEntryKey(summary) ?: return
        val variants = (summary.lengthResults.values + summary.alternatives).map { historyVariantKey(it) } + ""
        deletions.removeAll { it.entryKey == key && it.variantKey in variants }
    }

    override suspend fun getAllSourceLinks(): List<String> = items.mapNotNull { it.sourceLink }
    override suspend fun getAllSummaries(): List<HistorySummary> = items.toList()
    override suspend fun forEachSummaryPage(pageSize: Int, action: suspend (List<HistorySummary>) -> Unit) {
        items.sortedBy { it.id }.chunked(pageSize).forEach { action(it) }
    }

    override suspend fun getSummariesByIds(ids: List<String>): List<HistorySummary> = items.filter { it.id in ids }

    override suspend fun deleteSummary(id: String) {
        deleted += id
        items.firstOrNull { it.id == id }?.let { entry ->
            historyEntryKey(entry)?.let { deletions += HistoryDeletion(it, "", nowMillis) }
        }
        items.removeAll { it.id == id }
    }

    override suspend fun recordResultRemoval(summary: HistorySummary, result: HistoryLengthResult) {
        historyEntryKey(summary)?.let { deletions += HistoryDeletion(it, historyVariantKey(result), nowMillis) }
    }

    override suspend fun recordDeletions(deletions: List<HistoryDeletion>) {
        deletions.forEach { new ->
            val old = this.deletions.firstOrNull { it.entryKey == new.entryKey && it.variantKey == new.variantKey }
            if (old == null || old.deletedAt < new.deletedAt) {
                this.deletions.remove(old)
                this.deletions += new
            }
        }
    }

    override suspend fun getDeletions(): List<HistoryDeletion> = deletions.toList()

    override suspend fun pruneDeletions(olderThan: Long) {
        deletions.removeAll { it.deletedAt < olderThan }
    }

    override suspend fun applySyncResult(upserts: List<HistorySummary>, deleteIds: List<String>) {
        upserts.forEach { addSummary(it) }
        items.removeAll { it.id in deleteIds }
    }

    override suspend fun restoreHistory(
        upserts: List<HistorySummary>,
        deleteIds: List<String>,
        deletions: List<HistoryDeletion>,
    ) {
        upserts.forEach { addSummary(it) }
        deletions.forEach { new ->
            this.deletions.removeAll { it.entryKey == new.entryKey && it.variantKey == new.variantKey }
            this.deletions += new
        }
        items.removeAll { it.id in deleteIds }
    }
}

/** In-memory kept questions for tests. */
class FakeHistoryQuestionRepository : HistoryQuestionRepository {
    val questions = mutableListOf<HistoryQuestion>()
    val deletions = mutableListOf<QuestionDeletion>()

    /** The time written into the deletion of a question deleted with [delete]. */
    var now = 0L

    override suspend fun getByEntryKey(entryKey: String): List<HistoryQuestion> =
        questions.filter { it.entryKey == entryKey }.sortedWith(compareBy({ it.askedAt }, { it.id }))

    override fun observeCounts(): Flow<Map<String, Int>> =
        flowOf(questions.groupingBy { it.entryKey }.eachCount())

    override suspend fun getAll(): List<HistoryQuestion> =
        questions.sortedWith(compareBy({ it.entryKey }, { it.askedAt }, { it.id }))

    override suspend fun getDeletions(): List<QuestionDeletion> = deletions.toList()

    override suspend fun applySync(upserts: List<HistoryQuestion>, deleteIds: List<String>, deletions: List<QuestionDeletion>) {
        upserts.forEach { add(it) }
        deletions.forEach { deletion ->
            this.deletions.removeAll { it.id == deletion.id }
            this.deletions += deletion
        }
        questions.removeAll { it.id in deleteIds }
    }

    override suspend fun recordDeletions(deletions: List<QuestionDeletion>) {
        deletions.forEach { deletion ->
            val known = this.deletions.firstOrNull { it.id == deletion.id }
            if (known == null || known.deletedAt < deletion.deletedAt) {
                this.deletions.removeAll { it.id == deletion.id }
                this.deletions += deletion
            }
        }
    }

    override suspend fun pruneDeletions(olderThan: Long) {
        deletions.removeAll { it.deletedAt < olderThan }
    }

    override suspend fun add(question: HistoryQuestion) {
        questions.removeAll { it.id == question.id }
        questions += question
    }

    override suspend fun delete(id: String): HistoryQuestion? {
        val found = questions.firstOrNull { it.id == id } ?: return null
        questions.remove(found)
        deletions += QuestionDeletion(id, found.entryKey, now)
        return found
    }

    override suspend fun restore(questions: List<HistoryQuestion>) {
        questions.forEach { question ->
            add(question)
            deletions.removeAll { it.id == question.id }
        }
    }

    override suspend fun deleteOfEntry(entryKey: String): List<HistoryQuestion> {
        val removed = getByEntryKey(entryKey)
        questions.removeAll { it.entryKey == entryKey }
        return removed
    }
}
