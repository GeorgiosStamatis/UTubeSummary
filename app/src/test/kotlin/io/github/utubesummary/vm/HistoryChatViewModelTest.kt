package io.github.utubesummary.vm

import io.github.utubesummary.domain.provider.AppLocaleProvider
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.domain.provider.SourceTextStore
import io.github.utubesummary.domain.usecase.AskAboutHistoryEntryUseCase
import io.github.utubesummary.domain.usecase.KeptQuestions
import io.github.utubesummary.domain.usecase.KeptQuestionsImpl
import io.github.utubesummary.domain.usecase.NoKeptQuestions
import io.github.utubesummary.llm.AIProvider
import io.github.utubesummary.llm.LlmGateway
import io.github.utubesummary.llm.SummarizationOutcome
import io.github.utubesummary.llm.SummarizationRequest
import io.github.utubesummary.model.ChatExchange
import io.github.utubesummary.model.ExtractedContent
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.ProviderConfig
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.SummarySource
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.UserPreferences
import io.github.utubesummary.testutil.FakeHistoryQuestionRepository
import io.github.utubesummary.testutil.FakeProviderConfigRepository
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryChatViewModelTest {

    private class FakeGateway : LlmGateway {
        var extractFails = false
        val asked = mutableListOf<Pair<String, List<ChatExchange>>>()

        override suspend fun extractContent(source: SummarySource): ExtractedContent {
            if (extractFails) throw IOException("offline")
            return ExtractedContent(content = "the transcript")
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
            asked += question to history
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
    private val prefs = FakeUserPreferencesRepository().apply {
        prefs.value = UserPreferences(activeProvider = AIProvider.OPENAI.name)
    }
    private val configs = FakeProviderConfigRepository(
        mapOf(AIProvider.OPENAI.name to ProviderConfig(apiKey = "sk-secret", activeModel = "gpt-test"))
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val questions = FakeHistoryQuestionRepository()
    private var now = 1_000L
    private val keptQuestions = KeptQuestionsImpl(
        questions,
        prefs,
        object : Clock {
            override fun nowMillis(): Long = now
        },
    )

    private fun viewModel(scope: TestScope, kept: KeptQuestions = NoKeptQuestions) = HistoryChatViewModel(
        AskAboutHistoryEntryUseCase(
            userPreferencesRepository = prefs,
            aiProviderConfigRepository = configs,
            llmGateway = gateway,
            appLocaleProvider = object : AppLocaleProvider {
                override fun getCurrentLocale(): Locale = Locale.ENGLISH
            },
            sourceTextStore = MapStore(),
            sourceTextArchive = FakeSourceTextArchive(),
            ioDispatcher = UnconfinedTestDispatcher(scope.testScheduler),
        ),
        keptQuestions = kept,
    )

    private fun entry(id: String, link: String) = HistorySummary(
        id = id,
        title = "Video $id",
        type = SummaryType.VIDEO,
        sourceLink = link,
        length = SummaryLength.MEDIUM,
        lengthResults = mapOf(SummaryLength.MEDIUM to HistoryLengthResult(SummaryLength.MEDIUM, "summary of $id")),
    )

    private val first = entry("1", "https://www.youtube.com/watch?v=one")
    private val second = entry("2", "https://www.youtube.com/watch?v=two")

    @Test
    fun `a question gets its answer in the conversation of the entry`() = runTest {
        val viewModel = viewModel(this)

        viewModel.ask(first, "  What is it about? ")
        advanceUntilIdle()

        val turn = viewModel.chats.value.getValue("1").turns.single()
        assertEquals("What is it about?", turn.question)
        assertEquals("answer to What is it about?", turn.answer)
        assertFalse(viewModel.chats.value.getValue("1").isAsking)
    }

    @Test
    fun `every entry has its own conversation and earlier answers are sent along`() = runTest {
        val viewModel = viewModel(this)

        viewModel.ask(first, "one?")
        advanceUntilIdle()
        viewModel.ask(first, "two?")
        advanceUntilIdle()
        viewModel.ask(second, "other?")
        advanceUntilIdle()

        assertEquals(2, viewModel.chats.value.getValue("1").turns.size)
        assertEquals(1, viewModel.chats.value.getValue("2").turns.size)
        assertEquals(listOf(ChatExchange("one?", "answer to one?")), gateway.asked[1].second)
        assertTrue(gateway.asked[2].second.isEmpty(), "another video never mixes in")
    }

    @Test
    fun `an empty question is ignored`() = runTest {
        val viewModel = viewModel(this)

        viewModel.ask(first, "   ")

        assertTrue(viewModel.chats.value.isEmpty())
    }

    @Test
    fun `a text that cannot be fetched keeps the question and offers the summary`() = runTest {
        val viewModel = viewModel(this)
        gateway.extractFails = true

        viewModel.ask(first, "Q?")
        advanceUntilIdle()

        val turn = viewModel.chats.value.getValue("1").turns.single()
        assertNull(turn.answer)
        assertNotNull(turn.error)
        assertTrue(turn.sourceUnavailable)
        assertFalse(viewModel.chats.value.getValue("1").isAsking)
    }

    @Test
    fun `answering from the summary fills the same turn and marks it`() = runTest {
        val viewModel = viewModel(this)
        gateway.extractFails = true
        viewModel.ask(first, "Q?")
        advanceUntilIdle()

        viewModel.answerFromSummary(first, 0)
        advanceUntilIdle()

        val turn = viewModel.chats.value.getValue("1").turns.single()
        assertEquals("answer to Q?", turn.answer)
        assertTrue(turn.summaryOnly)
        assertFalse(turn.sourceUnavailable)
        assertNull(turn.error)
    }

    @Test
    fun `answering from the summary only works for a question whose text was unavailable`() = runTest {
        val viewModel = viewModel(this)
        viewModel.ask(first, "Q?")
        advanceUntilIdle()
        val asked = gateway.asked.size

        viewModel.answerFromSummary(first, 0)
        advanceUntilIdle()

        assertEquals(asked, gateway.asked.size)
        assertFalse(viewModel.chats.value.getValue("1").turns.single().summaryOnly)
    }

    @Test
    fun `trying again asks the same question in the same turn`() = runTest {
        val viewModel = viewModel(this)
        gateway.extractFails = true
        viewModel.ask(first, "Q?")
        advanceUntilIdle()
        gateway.extractFails = false

        viewModel.retry(first, 0)
        advanceUntilIdle()

        val turns = viewModel.chats.value.getValue("1").turns
        assertEquals(1, turns.size)
        assertEquals("answer to Q?", turns.single().answer)
        assertNull(turns.single().error)
        assertFalse(turns.single().summaryOnly)
        assertFalse(viewModel.chats.value.getValue("1").isAsking)
    }

    @Test
    fun `trying again only works for a failed turn`() = runTest {
        val viewModel = viewModel(this)
        viewModel.ask(first, "Q?")
        advanceUntilIdle()
        val asked = gateway.asked.size

        viewModel.retry(first, 0)
        advanceUntilIdle()

        assertEquals(asked, gateway.asked.size)
    }

    @Test
    fun `a retry that fails again keeps the error and the button`() = runTest {
        val viewModel = viewModel(this)
        gateway.extractFails = true
        viewModel.ask(first, "Q?")
        advanceUntilIdle()

        viewModel.retry(first, 0)
        advanceUntilIdle()

        val turn = viewModel.chats.value.getValue("1").turns.single()
        assertNull(turn.answer)
        assertNotNull(turn.error)
        assertTrue(turn.sourceUnavailable)
    }

    @Test
    fun `an answered question is kept with its entry`() = runTest {
        val viewModel = viewModel(this, keptQuestions)
        now = 7_000L

        viewModel.ask(first, "What is it about?")
        advanceUntilIdle()

        val turn = viewModel.chats.value.getValue("1").turns.single()
        val kept = questions.questions.single()
        assertEquals(turn.id, kept.id)
        assertEquals(7_000L, turn.askedAt)
        assertEquals(historyEntryKey(first), kept.entryKey)
        assertEquals("What is it about?", kept.question)
        assertEquals("answer to What is it about?", kept.answer)
        assertEquals("OPENAI", kept.provider)
        assertEquals("gpt-test", kept.model)
    }

    @Test
    fun `a failed question is not kept and an answer from the summary is marked`() = runTest {
        val viewModel = viewModel(this, keptQuestions)
        gateway.extractFails = true

        viewModel.ask(first, "Q?")
        advanceUntilIdle()
        assertTrue(questions.questions.isEmpty())

        viewModel.answerFromSummary(first, 0)
        advanceUntilIdle()
        assertTrue(questions.questions.single().fromSummary)
    }

    @Test
    fun `opening an entry brings its kept questions back and new ones continue them`() = runTest {
        questions.add(HistoryQuestion("aaaaaaaaaaaaaaaa", historyEntryKey(first)!!, "old?", "old answer", askedAt = 500L))
        val viewModel = viewModel(this, keptQuestions)

        viewModel.open(first)
        advanceUntilIdle()
        viewModel.ask(first, "new?")
        advanceUntilIdle()

        val turns = viewModel.chats.value.getValue("1").turns
        assertEquals(listOf("old?", "new?"), turns.map { it.question })
        assertEquals(listOf(ChatExchange("old?", "old answer")), gateway.asked.single().second)
        assertEquals(2, questions.questions.size)
    }

    @Test
    fun `the kept questions of another entry do not show up`() = runTest {
        questions.add(HistoryQuestion("aaaaaaaaaaaaaaaa", historyEntryKey(second)!!, "other?", "x", askedAt = 500L))
        val viewModel = viewModel(this, keptQuestions)

        viewModel.open(first)
        advanceUntilIdle()

        assertTrue(viewModel.chats.value["1"]?.turns.orEmpty().isEmpty())
    }

    @Test
    fun `a deleted question disappears and Undo puts it back in its place`() = runTest {
        val viewModel = viewModel(this, keptQuestions)
        now = 1_000L
        viewModel.ask(first, "one?")
        advanceUntilIdle()
        now = 2_000L
        viewModel.ask(first, "two?")
        advanceUntilIdle()
        val firstId = viewModel.chats.value.getValue("1").turns.first().id!!
        val emitted = mutableListOf<DeletedQuestion>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.deletedQuestions.toList(emitted) }

        viewModel.deleteQuestion(first, firstId)
        advanceUntilIdle()

        assertEquals(listOf("two?"), viewModel.chats.value.getValue("1").turns.map { it.question })
        assertEquals(1, questions.questions.size)
        assertEquals(listOf(firstId), emitted.map { it.question.id })

        viewModel.undoDeleteQuestion(emitted.single())
        advanceUntilIdle()

        assertEquals(listOf("one?", "two?"), viewModel.chats.value.getValue("1").turns.map { it.question })
        assertEquals(2, questions.questions.size)
        job.cancel()
    }
}
