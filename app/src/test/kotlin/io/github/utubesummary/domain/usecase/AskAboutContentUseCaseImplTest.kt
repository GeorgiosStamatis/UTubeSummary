package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.AppLocaleProvider
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.exception.SummaryException
import ai.koog.prompt.executor.clients.LLMClientException
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.SummarizationOutcome
import io.github.utubesummary.llm.SummarizationRequest
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.model.estimateTokens
import io.github.utubesummary.model.modelContextKey
import io.github.utubesummary.testutil.FakeProviderConfigRepository
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale
import io.github.utubesummary.model.ExtractedContent

class AskAboutContentUseCaseImplTest {

    private class FakeGateway : LlmGateway {
        var answer: () -> String = { "An answer" }
        var sourceText: String? = null
        var history: List<ChatExchange>? = null
        var question: String? = null

        /** Every text a question was asked with, in order. */
        val texts = mutableListOf<String>()

        override suspend fun summarize(request: SummarizationRequest, source: SummarySource): SummarizationOutcome =
            error("not used")

        override suspend fun extractContent(source: SummarySource): ExtractedContent = error("not used")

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
            this.sourceText = sourceText
            this.history = history
            this.question = question
            texts += sourceText
            return answer()
        }
    }

    private val store = object : SourceTextStore {
        val texts = mutableMapOf<String, String>()
        override fun put(key: String, text: String) { texts[key] = text }
        override fun get(key: String): String? = texts[key]
        override fun putContent(key: String, content: ExtractedContent) { texts[key] = content.content }
        override fun getContent(key: String): ExtractedContent? = texts[key]?.let { ExtractedContent(content = it) }
    }
    private val gateway = FakeGateway()
    private val prefs = FakeUserPreferencesRepository().apply {
        prefs.value = UserPreferences(activeProvider = AIProvider.OPENAI.name)
    }
    private val configs = FakeProviderConfigRepository(
        mapOf(AIProvider.OPENAI.name to ProviderConfig(apiKey = "sk-secret", activeModel = "gpt-test"))
    )
    private val useCase = AskAboutContentUseCaseImpl(
        userPreferencesRepository = prefs,
        aiProviderConfigRepository = configs,
        llmGateway = gateway,
        appLocaleProvider = object : AppLocaleProvider {
            override fun getCurrentLocale(): Locale = Locale.ENGLISH
        },
        sourceTextStore = store,
    )

    @Test
    fun `a question is answered from the stored text with the earlier exchanges`() = runTest {
        store.put("https://example.com/post", "the stored article")
        val earlier = listOf(ChatExchange("First?", "Yes."))

        val result = useCase("https://example.com/post", earlier, "And then?")

        assertEquals("An answer", result.getOrThrow().text)
        assertEquals("the stored article", gateway.sourceText)
        assertEquals(earlier, gateway.history)
        assertEquals("And then?", gateway.question)
    }

    private fun withWindow(tokens: Int) {
        prefs.prefs.value = prefs.prefs.value.copy(
            modelContextTokens = mapOf(modelContextKey(AIProvider.OPENAI.name, "gpt-test") to tokens)
        )
    }

    @Test
    fun `a text longer than the window the user entered is shortened and says so`() = runTest {
        withWindow(8_000)
        store.put("input", "word ".repeat(40_000))

        val answer = useCase("input", emptyList(), "Q?").getOrThrow()

        assertTrue(answer.textShortened)
        assertTrue(gateway.texts.single().length < 200_000)
        assertTrue(estimateTokens(gateway.texts.single()) <= 8_000)
        assertTrue(gateway.texts.single().startsWith("word word word"))
    }

    @Test
    fun `a text that fits the window is sent whole`() = runTest {
        withWindow(1_000_000)
        store.put("input", "word ".repeat(40_000))

        val answer = useCase("input", emptyList(), "Q?").getOrThrow()

        assertFalse(answer.textShortened)
        assertEquals("word ".repeat(40_000), gateway.texts.single())
    }

    @Test
    fun `when the window is not known the text is sent whole`() = runTest {
        store.put("input", "word ".repeat(200_000))

        val answer = useCase("input", emptyList(), "Q?").getOrThrow()

        assertFalse(answer.textShortened)
        assertEquals(200_000 * 5, gateway.texts.single().length)
        // Above 100,000 tokens: the answer carries the number for the hint.
        assertTrue(answer.largeTextTokens > 100_000)
    }

    @Test
    fun `a refusal as too long is retried once with half the text`() = runTest {
        store.put("input", "word ".repeat(40_000))
        var calls = 0
        gateway.answer = {
            calls++
            if (calls == 1) throw LLMClientException("Error from client: Status code: 400 context_length_exceeded") else "Short answer"
        }

        val answer = useCase("input", emptyList(), "Q?").getOrThrow()

        assertEquals("Short answer", answer.text)
        assertTrue(answer.textShortened)
        assertEquals(2, gateway.texts.size)
        assertTrue(gateway.texts[1].length < gateway.texts[0].length * 0.6)
    }

    @Test
    fun `when the half text is refused too the error is reported`() = runTest {
        store.put("input", "word ".repeat(40_000))
        gateway.answer = { throw LLMClientException("Error from client: Status code: 400 context_length_exceeded") }

        val error = useCase("input", emptyList(), "Q?").exceptionOrNull()

        assertTrue(error is SummaryException.ContextLengthException)
        assertEquals(2, gateway.texts.size)
    }

    @Test
    fun `another kind of error is not retried`() = runTest {
        store.put("input", "word ".repeat(40_000))
        gateway.answer = { throw RuntimeException("boom") }

        useCase("input", emptyList(), "Q?")

        assertEquals(1, gateway.texts.size)
    }

    @Test
    fun `availability follows the stored text`() {
        assertFalse(useCase.isAvailable("https://example.com/post"))

        store.put("https://example.com/post", "text")

        assertTrue(useCase.isAvailable("https://example.com/post"))
    }

    @Test
    fun `without stored text there is no content to ask about`() = runTest {
        val result = useCase("https://example.com/unknown", emptyList(), "Question?")

        assertTrue(result.exceptionOrNull() is SummaryException.NoContentException)
        assertEquals(null, gateway.question)
    }

    @Test
    fun `a blank answer counts as no content`() = runTest {
        store.put("input", "text")
        gateway.answer = { "   " }

        assertTrue(useCase("input", emptyList(), "Q?").exceptionOrNull() is SummaryException.NoContentException)
    }

    @Test
    fun `a failure carries the request context`() = runTest {
        store.put("input", "text")
        gateway.answer = { throw RuntimeException("boom") }

        val error = useCase("input", emptyList(), "Q?").exceptionOrNull() as SummaryException

        assertTrue(error.technicalDetails.orEmpty().contains("Provider: OPENAI"))
    }
}
