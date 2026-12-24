package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.AppLocaleProvider
import io.github.utubesummary.domain.provider.MAX_SAVED_TEXT_CHARS
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.SummarizationOutcome
import io.github.utubesummary.llm.SummarizationRequest
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.ExtractedContent
import io.github.utubesummary.model.HistoryAskPhase
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.testutil.FakeProviderConfigRepository
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class AskAboutHistoryEntryUseCaseTest {

    private val link = "https://www.youtube.com/watch?v=abc"
    private val key = historyEntryKey(link, null)!!

    private class FakeGateway : LlmGateway {
        var content = ExtractedContent(content = "fetched transcript")
        var extractFailure: Throwable? = null
        var askFailure: Throwable? = null

        /** Virtual time the fetch and the answer take, so a test can make them hang. */
        var extractDelayMillis = 0L
        var askDelayMillis = 0L
        val extracted = mutableListOf<SummarySource>()
        val asked = mutableListOf<String>()

        override suspend fun extractContent(source: SummarySource): ExtractedContent {
            extracted += source
            if (extractDelayMillis > 0) delay(extractDelayMillis)
            extractFailure?.let { throw it }
            return content
        }

        override suspend fun askQuestion(
            provider: AIProvider,
            apiKey: String,
            baseUrl: String?,
            model: String?,
            appLanguage: Locale,
            sourceText: String,
            history: List<ChatExchange>,
            question: String,
        ): String {
            if (askDelayMillis > 0) delay(askDelayMillis)
            askFailure?.let { throw it }
            asked += sourceText
            return "answer to $question"
        }

        override suspend fun summarize(request: SummarizationRequest, source: SummarySource): SummarizationOutcome =
            error("not used")
    }

    private class MapStore : SourceTextStore {
        val contents = mutableMapOf<String, ExtractedContent>()
        override fun put(key: String, text: String) { contents[key] = ExtractedContent(content = text) }
        override fun get(key: String): String? = contents[key]?.content
        override fun putContent(key: String, content: ExtractedContent) { contents[key] = content }
        override fun getContent(key: String): ExtractedContent? = contents[key]
    }

    private val gateway = FakeGateway()
    private val store = MapStore()
    private val archive = FakeSourceTextArchive()
    private val prefs = FakeUserPreferencesRepository().apply {
        prefs.value = UserPreferences(activeProvider = AIProvider.OPENAI.name)
    }
    private val configs = FakeProviderConfigRepository(
        mapOf(AIProvider.OPENAI.name to ProviderConfig(apiKey = "sk-secret", activeModel = "gpt-test"))
    )

    private fun useCase(scope: TestScope) = AskAboutHistoryEntryUseCase(
        userPreferencesRepository = prefs,
        aiProviderConfigRepository = configs,
        llmGateway = gateway,
        appLocaleProvider = object : AppLocaleProvider {
            override fun getCurrentLocale(): Locale = Locale.ENGLISH
        },
        sourceTextStore = store,
        sourceTextArchive = archive,
        ioDispatcher = UnconfinedTestDispatcher(scope.testScheduler),
    )

    private fun entry(
        type: SummaryType = SummaryType.VIDEO,
        sourceLink: String? = link,
        sourceText: String? = null,
    ) = HistorySummary(
        title = "A video",
        author = "Someone",
        type = type,
        sourceLink = sourceLink,
        sourceText = sourceText,
        length = SummaryLength.MEDIUM,
        lengthResults = mapOf(
            SummaryLength.MEDIUM to HistoryLengthResult(
                length = SummaryLength.MEDIUM,
                summary = "The summary text",
                overview = "The overview",
                keyPoints = listOf("first point", "second point"),
            )
        ),
    )

    @Test
    fun `a document whose file is not on this device says so and offers the summary`() = runTest {
        gateway.extractFailure = FileNotFoundException("content://doc/1")

        val answer = useCase(this)(entry(type = SummaryType.DOCUMENT, sourceLink = "content://doc/1"), emptyList(), "Q?")

        assertTrue((answer as HistoryAnswer.SourceUnavailable).error is SummaryException.DocumentNotHereException)
    }

    @Test
    fun `the same failure for another kind of entry keeps the general file message`() = runTest {
        gateway.extractFailure = FileNotFoundException("x")

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue((answer as HistoryAnswer.SourceUnavailable).error is SummaryException.FileUnavailableException)
    }

    @Test
    fun `an answer from a text that was cut at the limit says so`() = runTest {
        archive.texts[key] = "x".repeat(MAX_SAVED_TEXT_CHARS)

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        // 1,000,000 characters of ASCII are about 250,000 tokens: above the "large text" line, so the hint number is set.
        assertEquals(
            HistoryAnswer.Answer("answer to Q?", summaryOnly = false, textCut = true, largeTextTokens = 250_000, provider = "OPENAI", model = "gpt-test"),
            answer,
        )
    }

    @Test
    fun `a saved text is used and nothing is fetched`() = runTest {
        archive.texts[key] = "saved transcript"

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertEquals(HistoryAnswer.Answer("answer to Q?", summaryOnly = false, provider = "OPENAI", model = "gpt-test"), answer)
        assertEquals(listOf("saved transcript"), gateway.asked)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `the text in memory is used before fetching`() = runTest {
        store.put(link, "memory transcript")

        useCase(this)(entry(), emptyList(), "Q?")

        assertEquals(listOf("memory transcript"), gateway.asked)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `an entry without a saved text is fetched again and the text is saved`() = runTest {
        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertEquals(HistoryAnswer.Answer("answer to Q?", summaryOnly = false, provider = "OPENAI", model = "gpt-test"), answer)
        assertEquals(listOf(SummarySource.Video(link)), gateway.extracted)
        assertEquals("fetched transcript", archive.texts[key])
        assertEquals("fetched transcript", store.get(link))
    }

    @Test
    fun `with saving switched off the fetched text is not saved`() = runTest {
        prefs.prefs.value = prefs.prefs.value.copy(keepSourceText = false)

        useCase(this)(entry(), emptyList(), "Q?")

        assertTrue(archive.texts.isEmpty())
        assertEquals(listOf("fetched transcript"), gateway.asked)
    }

    @Test
    fun `an article and a document are fetched with their own source`() = runTest {
        useCase(this)(entry(SummaryType.ARTICLE, "https://example.com/a"), emptyList(), "Q?")
        useCase(this)(entry(SummaryType.DOCUMENT, "content://docs/1"), emptyList(), "Q?")

        assertEquals(SummarySource.Article("https://example.com/a"), gateway.extracted[0])
        assertEquals(SummarySource.Document(filename = "A video", uri = "content://docs/1"), gateway.extracted[1])
    }

    @Test
    fun `a pasted text entry answers from its own text`() = runTest {
        val answer = useCase(this)(
            entry(type = SummaryType.TEXT, sourceLink = null, sourceText = "the pasted words"), emptyList(), "Q?",
        )

        assertEquals(HistoryAnswer.Answer("answer to Q?", summaryOnly = false, provider = "OPENAI", model = "gpt-test"), answer)
        assertEquals(listOf("the pasted words"), gateway.asked)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `a text that cannot be fetched is reported so the summary can be offered`() = runTest {
        gateway.extractFailure = IOException("offline")

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue(answer is HistoryAnswer.SourceUnavailable)
        assertTrue(gateway.asked.isEmpty())
        assertTrue(archive.texts.isEmpty())
    }

    @Test
    fun `an empty fetched text counts as unavailable`() = runTest {
        gateway.content = ExtractedContent(content = "  ")

        assertTrue(useCase(this)(entry(), emptyList(), "Q?") is HistoryAnswer.SourceUnavailable)
    }

    @Test
    fun `the summary only answer is made from the stored summaries`() = runTest {
        val answer = useCase(this)(entry(), emptyList(), "Q?", summaryOnly = true)

        assertEquals(HistoryAnswer.Answer("answer to Q?", summaryOnly = true, provider = "OPENAI", model = "gpt-test"), answer)
        val used = gateway.asked.single()
        assertTrue("The overview" in used && "first point" in used && "The summary text" in used && "A video" in used)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `a failing saved text store does not fail the answer`() = runTest {
        archive.failSave = true

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue(answer is HistoryAnswer.Answer)
    }

    @Test
    fun `without a selected provider the question fails before anything is fetched`() = runTest {
        prefs.prefs.value = UserPreferences()

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue((answer as HistoryAnswer.Failed).error is SummaryException.NoKeyException)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `a provider error is a failure and is not mixed up with an unavailable text`() = runTest {
        archive.texts[key] = "saved transcript"
        gateway.askFailure = IOException("provider down")

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue(answer is HistoryAnswer.Failed)
    }

    @Test
    fun `the secret key is not in the technical details of an error`() = runTest {
        archive.texts[key] = "saved transcript"
        gateway.askFailure = IOException("provider down")

        val failed = useCase(this)(entry(), emptyList(), "Q?") as HistoryAnswer.Failed

        assertTrue("sk-secret" !in failed.error.technicalDetails.orEmpty())
    }

    // --- never waiting for ever ---

    @Test
    fun `a text that takes too long to fetch is unavailable after the timeout`() = runTest {
        gateway.extractDelayMillis = 3_600_000L

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue((answer as HistoryAnswer.SourceUnavailable).error is SummaryException.TimeoutException)
        assertTrue(gateway.asked.isEmpty())
    }

    @Test
    fun `an answer that takes too long fails after the timeout`() = runTest {
        archive.texts[key] = "saved transcript"
        gateway.askDelayMillis = 3_600_000L

        val answer = useCase(this)(entry(), emptyList(), "Q?")

        assertTrue((answer as HistoryAnswer.Failed).error is SummaryException.TimeoutException)
    }

    @Test
    fun `the phases are reported in order`() = runTest {
        val phases = mutableListOf<HistoryAskPhase>()

        useCase(this)(entry(), emptyList(), "Q?", onPhase = { phases += it })

        assertEquals(listOf(HistoryAskPhase.LoadingText, HistoryAskPhase.Answering), phases)
    }

    @Test
    fun `the summary only answer skips the loading phase`() = runTest {
        val phases = mutableListOf<HistoryAskPhase>()

        useCase(this)(entry(), emptyList(), "Q?", summaryOnly = true, onPhase = { phases += it })

        assertEquals(listOf(HistoryAskPhase.Answering), phases)
    }
}
