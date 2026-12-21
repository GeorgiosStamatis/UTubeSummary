package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.domain.provider.MAX_SAVED_TEXT_CHARS
import io.github.utubesummary.domain.provider.SourceTextArchive
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.exception.toSummaryException
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.Transcript
import io.github.utubesummary.model.historyEntryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

/** The transcript of what was summarized: for the result on Home, and for an entry in History. */
interface GetTranscriptUseCase {
    /** The text of [input] while it is in memory (it was summarized in this session); null otherwise. */
    fun forInput(input: String): Transcript?

    /** The text of a History entry: saved, in memory or fetched again; a failure says why it is not available. */
    suspend fun forEntry(entry: HistorySummary): Result<Transcript>

    /** Whether the transcript menu is offered for [entry]: a document needs its saved text, everything else can be read again. */
    suspend fun isAvailable(entry: HistorySummary): Boolean
}

/** Used where no transcript is wanted (tests). */
object NoTranscript : GetTranscriptUseCase {
    override fun forInput(input: String): Transcript? = null
    override suspend fun forEntry(entry: HistorySummary): Result<Transcript> =
        Result.failure(SummaryException.NoContentException())

    override suspend fun isAvailable(entry: HistorySummary): Boolean = false
}

class GetTranscriptUseCaseImpl @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val sourceTextStore: SourceTextStore,
    private val sourceTextArchive: SourceTextArchive,
    private val llmGateway: LlmGateway,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : GetTranscriptUseCase {

    override fun forInput(input: String): Transcript? {
        val content = sourceTextStore.getContent(input) ?: return null
        if (content.content.isBlank()) return null
        return Transcript(
            title = content.title,
            author = content.author,
            link = input.trim().takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) },
            languageCode = content.languageCode,
            text = content.content,
        )
    }

    override suspend fun forEntry(entry: HistorySummary): Result<Transcript> = withContext(ioDispatcher) {
        try {
            val keep = userPreferencesRepository.preferencesFlow.first().keepSourceText
            val text = try {
                withTimeout(LOAD_TEXT_TIMEOUT_MILLIS) {
                    loadEntrySourceText(entry, keep, sourceTextArchive, sourceTextStore, llmGateway)
                }
            } catch (e: TimeoutCancellationException) {
                throw SummaryException.TimeoutException()
            }
            Result.success(
                Transcript(
                    title = entry.title,
                    author = entry.author,
                    link = entry.sourceLink?.takeIf { entry.type != SummaryType.TEXT && entry.type != SummaryType.DOCUMENT },
                    languageCode = entry.sourceLink?.let { sourceTextStore.getContent(it.trim())?.languageCode },
                    text = text,
                    textCut = text.length >= MAX_SAVED_TEXT_CHARS && entry.type != SummaryType.TEXT,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val error = e.toSummaryException()
            // The file of a document lives on the phone that read it.
            Result.failure(
                if (entry.type == SummaryType.DOCUMENT && error is SummaryException.FileUnavailableException) {
                    SummaryException.DocumentNotHereException()
                } else {
                    error
                }
            )
        }
    }

    override suspend fun isAvailable(entry: HistorySummary): Boolean = withContext(ioDispatcher) {
        when (entry.type) {
            SummaryType.TEXT -> !entry.sourceText.isNullOrBlank()
            SummaryType.VIDEO, SummaryType.ARTICLE -> !entry.sourceLink.isNullOrBlank()
            SummaryType.DOCUMENT -> historyEntryKey(entry)?.let { sourceTextArchive.load(it) != null } ?: false
        }
    }
}
