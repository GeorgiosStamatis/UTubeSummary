package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.exception.SummaryException
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.SummarizationOutcome
import io.github.utubesummary.llm.SummarizationRequest
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.ExtractedContent
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.FileNotFoundException
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class GetTranscriptUseCaseTest {

    private val link = "https://www.youtube.com/watch?v=abc"
    private val key = historyEntryKey(link, null)!!

    private class FakeGateway : LlmGateway {
        var content = ExtractedContent(content = "fetched transcript", languageCode = "en")
        var extractFailure: Throwable? = null
        val extracted = mutableListOf<SummarySource>()

        override suspend fun extractContent(source: SummarySource): ExtractedContent {
            extracted += source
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
        ): String = error("not used")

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
    private val prefs = FakeUserPreferencesRepository()

    private fun useCase(scope: TestScope) = GetTranscriptUseCaseImpl(
        userPreferencesRepository = prefs,
        sourceTextStore = store,
        sourceTextArchive = archive,
        llmGateway = gateway,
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
    )

    @Test
    fun `the text of a result on Home is the content in memory`() = runTest {
        store.putContent(link, ExtractedContent(title = "T", author = "A", content = "the words", languageCode = "fr"))

        val transcript = useCase(this).forInput(link)

        assertEquals("the words", transcript?.text)
        assertEquals("T", transcript?.title)
        assertEquals(link, transcript?.link)
        assertEquals("fr", transcript?.languageCode)
    }

    @Test
    fun `a pasted text has no link and a text that is gone has no transcript`() = runTest {
        store.putContent("hello there", ExtractedContent(content = "hello there"))

        assertNull(useCase(this).forInput("hello there")?.link)
        assertNull(useCase(this).forInput("https://example.com/other"))
    }

    @Test
    fun `an entry uses the saved text and fetches nothing`() = runTest {
        archive.texts[key] = "saved transcript"

        val transcript = useCase(this).forEntry(entry()).getOrThrow()

        assertEquals("saved transcript", transcript.text)
        assertEquals(link, transcript.link)
        assertTrue(gateway.extracted.isEmpty())
    }

    @Test
    fun `an entry without a saved text is fetched again and saved`() = runTest {
        val transcript = useCase(this).forEntry(entry()).getOrThrow()

        assertEquals("fetched transcript", transcript.text)
        assertEquals(1, gateway.extracted.size)
        assertEquals("fetched transcript", archive.texts[key])
    }

    @Test
    fun `the text of a pasted-text entry is the entry itself`() = runTest {
        val transcript = useCase(this)
            .forEntry(entry(type = SummaryType.TEXT, sourceLink = null, sourceText = "my own text"))
            .getOrThrow()

        assertEquals("my own text", transcript.text)
        assertNull(transcript.link)
    }

    @Test
    fun `a failing fetch is a failure with the reason`() = runTest {
        gateway.extractFailure = SummaryException.NoInternetException()

        val result = useCase(this).forEntry(entry())

        assertTrue(result.exceptionOrNull() is SummaryException.NoInternetException)
    }

    @Test
    fun `a document whose file is not here says so`() = runTest {
        gateway.extractFailure = FileNotFoundException("content://doc/1")

        val result = useCase(this).forEntry(entry(type = SummaryType.DOCUMENT, sourceLink = "content://doc/1"))

        assertTrue(result.exceptionOrNull() is SummaryException.DocumentNotHereException)
    }

    @Test
    fun `the menu is offered for links and texts, and for a document only with its saved text`() = runTest {
        val useCase = useCase(this)
        val document = entry(type = SummaryType.DOCUMENT, sourceLink = "content://doc/1")

        assertTrue(useCase.isAvailable(entry()))
        assertTrue(useCase.isAvailable(entry(type = SummaryType.TEXT, sourceLink = null, sourceText = "x")))
        assertFalse(useCase.isAvailable(document))

        archive.texts[historyEntryKey(document)!!] = "recognized text"
        assertTrue(useCase.isAvailable(document))
    }
}
