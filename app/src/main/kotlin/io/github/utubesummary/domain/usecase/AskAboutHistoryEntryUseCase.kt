package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.AppLocaleProvider
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.MAX_SAVED_TEXT_CHARS
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.domain.repository.AIProviderConfigRepository
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.HistoryAskPhase
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.estimateTokens
import io.github.utubesummary.model.historyEntryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What asking a question about a History entry gave. */
sealed interface HistoryAnswer {
    /**
     * [summaryOnly] is true when the answer was made from the stored summaries, not from the full text.
     * [textCut] is true when the saved text was cut at [MAX_SAVED_TEXT_CHARS], so the answer may miss its end.
     */
    data class Answer(
        val text: String,
        val summaryOnly: Boolean,
        val textCut: Boolean = false,
        /** The text was shortened to fit the model's context window (see [fitQuestion]). */
        val textShortened: Boolean = false,
        /** The estimated tokens of the text sent when it is large ([LARGE_TEXT_TOKENS]); 0 otherwise. */
        val largeTextTokens: Int = 0,
        /** Who answered (`AIProvider` name and model id), kept with the question. */
        val provider: String? = null,
        val model: String? = null,
    ) : HistoryAnswer

    /** The text of the entry could not be read again; the summaries can still be used ([ask] with `summaryOnly`). */
    data class SourceUnavailable(val error: SummaryException) : HistoryAnswer

    /** The question could not be answered (no provider, no network, the provider refused). */
    data class Failed(val error: SummaryException) : HistoryAnswer
}

/** The text of an entry is read again from its source for at most this long. */
internal const val LOAD_TEXT_TIMEOUT_MILLIS = 90_000L

/** The provider has this long to answer. */
internal const val ANSWER_TIMEOUT_MILLIS = 180_000L

/** ...and this long when the text is large ([LARGE_TEXT_TOKENS]). */
internal const val LARGE_ANSWER_TIMEOUT_MILLIS = 300_000L

/**
 * Answers a question about an entry that is already in History. The text comes from the entry itself (pasted
 * text), from the text saved on this device, from memory, or is fetched again from the link, in this order; a
 * fetched text is saved (when that is switched on) so the next question needs no fetch. With `summaryOnly`
 * the answer is made from the stored summaries instead.
 */
class AskAboutHistoryEntryUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val aiProviderConfigRepository: AIProviderConfigRepository,
    private val llmGateway: LlmGateway,
    private val appLocaleProvider: AppLocaleProvider,
    private val sourceTextStore: SourceTextStore,
    private val sourceTextArchive: SourceTextArchive,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(
        entry: HistorySummary,
        history: List<ChatExchange>,
        question: String,
        summaryOnly: Boolean = false,
        onPhase: (HistoryAskPhase) -> Unit = {},
    ): HistoryAnswer = withContext(ioDispatcher) {
        var requestContext = ""
        try {
            val prefs = userPreferencesRepository.preferencesFlow.first()
            val configs = aiProviderConfigRepository.providerConfigsFlow.first()
            val active = resolveActiveProvider(prefs, configs)
            requestContext = active.description

            var textCut = false
            val sourceText = if (summaryOnly) {
                summaryAsText(entry)
            } else {
                onPhase(HistoryAskPhase.LoadingText)
                try {
                    withTimeout(LOAD_TEXT_TIMEOUT_MILLIS) { resolveSourceText(entry, prefs.keepSourceText) }
                        .also { textCut = it.length >= MAX_SAVED_TEXT_CHARS && entry.type != SummaryType.TEXT }
                } catch (e: TimeoutCancellationException) {
                    return@withContext HistoryAnswer.SourceUnavailable(SummaryException.TimeoutException())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val error = e.toSummaryException()
                    // The file of a document lives on the phone that read it; say so instead of "pick it again".
                    return@withContext HistoryAnswer.SourceUnavailable(
                        if (entry.type == SummaryType.DOCUMENT && error is SummaryException.FileUnavailableException) {
                            SummaryException.DocumentNotHereException()
                        } else {
                            error
                        }
                    )
                }
            }

            onPhase(HistoryAskPhase.Answering)
            val isLarge = estimateTokens(sourceText) > LARGE_TEXT_TOKENS
            val asked = try {
                withTimeout(if (isLarge) LARGE_ANSWER_TIMEOUT_MILLIS else ANSWER_TIMEOUT_MILLIS) {
                    llmGateway.askFitted(
                        active = active,
                        appLanguage = appLocaleProvider.getCurrentLocale(),
                        sourceText = sourceText,
                        history = history,
                        question = question,
                        windowTokens = if (summaryOnly) null else active.contextWindow(prefs, llmGateway),
                    )
                }
            } catch (e: TimeoutCancellationException) {
                throw SummaryException.TimeoutException()
            }
            if (asked.text.isBlank()) throw SummaryException.NoContentException()
            HistoryAnswer.Answer(
                text = asked.text,
                summaryOnly = summaryOnly,
                textCut = textCut,
                textShortened = asked.shortened,
                largeTextTokens = asked.sentTokens.takeIf { it > LARGE_TEXT_TOKENS } ?: 0,
                provider = active.provider.name,
                model = active.model,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val exception = e.toSummaryException()
            if (requestContext.isNotEmpty()) {
                exception.technicalDetails = requestContext + "\n" + exception.technicalDetails.orEmpty()
            }
            HistoryAnswer.Failed(exception)
        }
    }

    private suspend fun resolveSourceText(entry: HistorySummary, keep: Boolean): String =
        loadEntrySourceText(entry, keep, sourceTextArchive, sourceTextStore, llmGateway)
}

/**
 * The text of a History entry: its own text (pasted text), the text saved on this device, the text in memory, or the
 * text fetched again from the link (and saved when [keep] is on). Throws when none of them is available.
 */
internal suspend fun loadEntrySourceText(
    entry: HistorySummary,
    keep: Boolean,
    sourceTextArchive: SourceTextArchive,
    sourceTextStore: SourceTextStore,
    llmGateway: LlmGateway,
): String {
    if (entry.type == SummaryType.TEXT) {
        return entry.sourceText?.takeIf { it.isNotBlank() } ?: throw SummaryException.NoContentException()
    }
    val link = entry.sourceLink?.trim()?.takeIf { it.isNotEmpty() } ?: throw SummaryException.InvalidLinkException()
    val key = historyEntryKey(entry) ?: throw SummaryException.InvalidLinkException()

    sourceTextArchive.load(key)?.let { return it }
    sourceTextStore.get(link)?.let { return it }

    val source = when (entry.type) {
        SummaryType.VIDEO -> SummarySource.Video(link)
        SummaryType.ARTICLE -> SummarySource.Article(link)
        SummaryType.DOCUMENT -> SummarySource.Document(filename = entry.title, uri = link)
        SummaryType.TEXT -> throw SummaryException.InvalidLinkException()
    }
    val fresh = llmGateway.extractContent(source)
    if (fresh.content.isBlank()) throw SummaryException.NoContentException()
    sourceTextStore.putContent(link, fresh)
    if (keep) runCatching { sourceTextArchive.save(key, fresh.content) }
    return fresh.content
}

/** The stored summaries of an entry as one text: title, author, then every summary with its overview and key points. */
internal fun summaryAsText(entry: HistorySummary): String = buildString {
    append(entry.title)
    if (entry.author.isNotBlank()) append(" (").append(entry.author).append(")")
    entry.allResultsOldestFirst().forEach { result ->
        append("\n\n")
        result.overview?.takeIf { it.isNotBlank() }?.let { append(it).append("\n") }
        if (result.keyPoints.isNotEmpty()) {
            result.keyPoints.forEach { append("- ").append(it).append("\n") }
        }
        append(result.summary)
    }
}.trim()
