package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryType
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.newQuestionId
import io.github.utubesummary.testutil.FakeHistoryQuestionRepository
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSourceTextArchive
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KeptQuestionsTest {

    private val repository = FakeHistoryQuestionRepository()
    private val history = FakeHistoryRepository()
    private var now = 1_000L
    private val clock = object : Clock {
        override fun nowMillis(): Long = now
    }
    private val kept = KeptQuestionsImpl(repository, FakeUserPreferencesRepository(), clock)

    private val link = "https://www.youtube.com/watch?v=abcdefghijk"

    private fun entry(id: String, link: String?, text: String? = null) = HistorySummary(
        id = id,
        title = "Title $id",
        type = SummaryType.ARTICLE,
        sourceLink = link,
        sourceText = text,
        length = SummaryLength.MEDIUM,
        lengthResults = mapOf(SummaryLength.MEDIUM to HistoryLengthResult(SummaryLength.MEDIUM, "text $id")),
    )

    private suspend fun keep(key: String, question: String = "Who?", answer: String = "Me.") = kept.save(
        entryKey = key,
        question = question,
        answer = answer,
        provider = "OPENAI",
        model = "gpt",
        fromSummary = false,
        shortened = false,
        textCut = false,
    )

    @Test
    fun `a question id is 16 lowercase hex characters`() {
        repeat(20) { assertTrue(Regex("[0-9a-f]{16}").matches(newQuestionId())) }
        assertTrue(newQuestionId() != newQuestionId())
    }

    @Test
    fun `the key of an input is the key of the entry that summarizing it makes`() = runTest {
        assertEquals("video:yt:abcdefghijk", kept.keyOfInput(link))
        assertEquals("video:yt:abcdefghijk", kept.keyOfInput("https://youtu.be/abcdefghijk?si=x"))
        assertEquals(historyEntryKey("https://example.com/a", null), kept.keyOfInput("https://example.com/a"))
        assertEquals(historyEntryKey(null, "some pasted text"), kept.keyOfInput("some pasted text"))
        assertNull(kept.keyOfInput("   "))
    }

    @Test
    fun `the key of an entry is the same as the key of its input`() = runTest {
        assertEquals(kept.keyOfInput(link), kept.keyOf(entry("a", link)))
    }

    @Test
    fun `an answered question is kept with the time of the answer and trimmed`() = runTest {
        now = 5_000L
        val saved = keep("video:yt:x", question = "  Who is it?  ")

        assertEquals("Who is it?", saved.question)
        assertEquals(5_000L, saved.askedAt)
        assertEquals(listOf(saved), kept.load("video:yt:x"))
        assertEquals(emptyList<Any>(), kept.load("video:yt:other"))
    }

    @Test
    fun `the conversation comes back oldest first`() = runTest {
        now = 3_000L
        val second = keep("k", "second")
        now = 1_000L
        val first = keep("k", "first")

        assertEquals(listOf(first, second), kept.load("k"))
    }

    @Test
    fun `a deleted question is returned and can be put back`() = runTest {
        val saved = keep("k")

        val removed = kept.delete(saved.id)
        assertEquals(saved, removed)
        assertTrue(kept.load("k").isEmpty())

        kept.restore(removed!!)
        assertEquals(listOf(saved), kept.load("k"))
        assertNull(kept.delete("unknown"))
    }

    @Test
    fun `deleting an entry deletes its questions and puts them back with it`() = runTest {
        val a = entry("a", link)
        val b = entry("b", "https://example.com/b")
        history.added += listOf(a, b)
        val keyA = historyEntryKey(a)!!
        val keyB = historyEntryKey(b)!!
        now = 1_000L
        keep(keyA, "one")
        now = 2_000L
        keep(keyA, "two")
        keep(keyB, "other")

        val deleted = DeleteHistorySummariesUseCase(history, FakeSourceTextArchive(), repository)(listOf("a"))

        assertEquals(listOf("one", "two"), deleted.single().questions.map { it.question })
        assertTrue(repository.getByEntryKey(keyA).isEmpty())
        assertEquals(1, repository.getByEntryKey(keyB).size)

        RestoreHistorySummaryUseCase(history, repository)(deleted)

        assertEquals(listOf("one", "two"), repository.getByEntryKey(keyA).map { it.question })
    }

    @Test
    fun `deleting one entry returns its questions for undo`() = runTest {
        val a = entry("a", link)
        history.added += a
        val key = historyEntryKey(a)!!
        keep(key, "one")

        val questions = DeleteHistorySummaryUseCase(history, FakeSourceTextArchive(), repository)("a")

        assertEquals(listOf("one"), questions.map { it.question })
        assertTrue(repository.getByEntryKey(key).isEmpty())
        assertNotNull(questions.first().id)
    }

    @Test
    fun `a question kept before its entry exists stays and is found by its key`() = runTest {
        val saved = keep("video:yt:notyet")

        assertEquals(listOf(saved), kept.load("video:yt:notyet"))
        assertEquals(mapOf("video:yt:notyet" to 1), repository.observeCounts().let { flow ->
            var counts: Map<String, Int> = emptyMap()
            flow.collect { counts = it }
            counts
        })
    }
}
