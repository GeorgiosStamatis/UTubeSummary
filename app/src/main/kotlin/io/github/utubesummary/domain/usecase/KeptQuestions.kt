package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.repository.HistoryQuestionRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.newQuestionId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/**
 * What the screens need of the questions kept with the History entries (docs/SAVED_QUESTIONS.md): the key of an entry
 * or of the input on Home, the kept questions, and saving, deleting and putting back one question.
 */
interface KeptQuestions {
    /** The key of the entry that summarizing [input] makes or updates, by the same rules as Summarize; null if it has none. */
    suspend fun keyOfInput(input: String): String?

    /** The key of a History entry; null for an entry without a link or text. */
    fun keyOf(entry: HistorySummary): String?

    /** The kept questions of the entry with this key, oldest first. */
    suspend fun load(entryKey: String): List<HistoryQuestion>

    /** How many kept questions each entry key has (only keys that have some). */
    fun counts(): Flow<Map<String, Int>>

    /** Keeps an answered question; [HistoryQuestion.askedAt] is now. */
    suspend fun save(
        entryKey: String,
        question: String,
        answer: String,
        provider: String?,
        model: String?,
        fromSummary: Boolean,
        shortened: Boolean,
        textCut: Boolean,
    ): HistoryQuestion

    /** Deletes a kept question and returns it, so the deletion can be undone. */
    suspend fun delete(id: String): HistoryQuestion?

    /** Puts a deleted question back. */
    suspend fun restore(question: HistoryQuestion)
}

/** Keeps nothing (tests, previews). */
object NoKeptQuestions : KeptQuestions {
    override suspend fun keyOfInput(input: String): String? {
        val autoExtractUrl = userPreferencesRepository.preferencesFlow.first().autoExtractUrl
        return keyOfSource(classifySummarySource(input, autoExtractUrl, documentName = null))
    }

    private fun keyOfSource(source: SummarySource): String? = when (source) {
        is SummarySource.Video -> historyEntryKey(source.url, null)
        is SummarySource.Article -> historyEntryKey(source.url, null)
        is SummarySource.Document -> historyEntryKey(source.uri, null)
        is SummarySource.Text -> historyEntryKey(null, source.content)
        is SummarySource.Extracted -> keyOfSource(source.original)
        SummarySource.None -> null
    }

    override fun keyOf(entry: HistorySummary): String? = null
    override suspend fun load(entryKey: String): List<HistoryQuestion> = emptyList()
    override fun counts(): Flow<Map<String, Int>> = flowOf(emptyMap())

    override suspend fun save(
        entryKey: String,
        question: String,
        answer: String,
        provider: String?,
        model: String?,
        fromSummary: Boolean,
        shortened: Boolean,
        textCut: Boolean,
    ): HistoryQuestion = HistoryQuestion(newQuestionId(), entryKey, question, answer, 0L)

    override suspend fun delete(id: String): HistoryQuestion? = null
    override suspend fun restore(question: HistoryQuestion) = Unit
}

class KeptQuestionsImpl @Inject constructor(
    private val repository: HistoryQuestionRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
) : KeptQuestions {

    override suspend fun keyOfInput(input: String): String? {
        val autoExtractUrl = userPreferencesRepository.preferencesFlow.first().autoExtractUrl
        return when (val source = classifySummarySource(input, autoExtractUrl, documentName = null)) {
            is SummarySource.Video -> historyEntryKey(source.url, null)
            is SummarySource.Article -> historyEntryKey(source.url, null)
            is SummarySource.Document -> historyEntryKey(source.uri, null)
            is SummarySource.Text -> historyEntryKey(null, source.content)
            is SummarySource.Extracted, SummarySource.None -> null
        }
    }

    override fun keyOf(entry: HistorySummary): String? = historyEntryKey(entry)

    override suspend fun load(entryKey: String): List<HistoryQuestion> = repository.getByEntryKey(entryKey)

    override fun counts(): Flow<Map<String, Int>> = repository.observeCounts()

    override suspend fun save(
        entryKey: String,
        question: String,
        answer: String,
        provider: String?,
        model: String?,
        fromSummary: Boolean,
        shortened: Boolean,
        textCut: Boolean,
    ): HistoryQuestion {
        val kept = HistoryQuestion(
            id = newQuestionId(),
            entryKey = entryKey,
            question = question.trim(),
            answer = answer,
            askedAt = clock.nowMillis(),
            provider = provider,
            model = model,
            fromSummary = fromSummary,
            shortened = shortened,
            textCut = textCut,
        )
        repository.add(kept)
        return kept
    }

    override suspend fun delete(id: String): HistoryQuestion? = repository.delete(id)

    override suspend fun restore(question: HistoryQuestion) = repository.restore(listOf(question))
}
