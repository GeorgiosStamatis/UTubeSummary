package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HistoryResultsTest {

    private fun result(
        text: String,
        length: SummaryLength = SummaryLength.MEDIUM,
        profileId: String? = null,
        language: String? = null,
        createdOn: Long = 0L,
    ) = HistoryLengthResult(
        length = length,
        summary = text,
        profileId = profileId,
        language = language,
        createdOn = createdOn,
    )

    @Test
    fun `an older entry without a profile counts as the Default profile`() {
        assertTrue(isSameVariant(result("a"), result("b", profileId = DEFAULT_PROFILE_ID)))
        assertFalse(isSameVariant(result("a"), result("b", profileId = "quick_brief")))
        assertFalse(isSameVariant(result("a", language = "fr"), result("b", language = "content")))
        assertFalse(isSameVariant(result("a"), result("b", length = SummaryLength.LONG)))
    }

    private fun entry(vararg results: HistoryLengthResult, pinnedAt: Long = 0L) = HistorySummary(
        title = "t",
        type = SummaryType.ARTICLE,
        sourceLink = "https://example.com/a",
        length = results.first().length,
        lengthResults = results.groupBy { it.length }.mapValues { it.value.first() },
        alternatives = results.drop(1).filter { r -> results.first { it.length == r.length } !== r },
        pinned = pinnedAt > 0,
        pinnedAt = pinnedAt,
    )

    @Test
    fun `latestOnly keeps the newest result whatever its length or profile`() {
        val summary = entry(
            result("short", SummaryLength.SHORT, createdOn = 100L),
            result("long", SummaryLength.LONG, profileId = "quick_brief", createdOn = 300L),
            result("medium", SummaryLength.MEDIUM, createdOn = 200L),
            pinnedAt = 50L,
        )

        val only = summary.latestOnly()

        assertEquals(listOf("long"), only.allResultsOldestFirst().map { it.summary })
        assertEquals(SummaryLength.LONG, only.length)
        assertEquals(setOf(SummaryLength.LONG), only.lengthResults.keys)
        assertTrue(only.alternatives.isEmpty())
        assertTrue(only.pinned)
        assertEquals(50L, only.pinnedAt)
        assertEquals("https://example.com/a", only.sourceLink)
    }

    @Test
    fun `latestOnly drops the older alternatives of the same length`() {
        val summary = entry(
            result("new", createdOn = 300L),
            result("old", profileId = "a", createdOn = 100L),
        )

        assertEquals(listOf("new"), summary.latestOnly().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `an entry with one result is returned unchanged`() {
        val summary = entry(result("only", createdOn = 10L))

        assertTrue(summary === summary.latestOnly())
    }

    @Test
    fun `the newest order prefers a real summary over a bare imported one made at the same time`() {
        val bare = result("same")
        val real = result("same", profileId = "default").copy(model = "gpt")

        assertTrue(newestResultOrder.compare(real, bare) > 0)
        assertTrue(newestResultOrder.compare(bare, real) < 0)
    }

    @Test
    fun `all results are listed oldest first across lengths with the current one last`() {
        val summary = HistorySummary(
            title = "t",
            type = SummaryType.ARTICLE,
            length = SummaryLength.MEDIUM,
            lengthResults = mapOf(SummaryLength.MEDIUM to result("newest", createdOn = 300L)),
            alternatives = listOf(
                result("middle", profileId = "a", createdOn = 200L),
                result("oldest", profileId = "b", createdOn = 100L),
                result("other length", SummaryLength.LONG, createdOn = 150L),
            ),
        )

        assertEquals(
            listOf("oldest", "other length", "middle", "newest"),
            summary.allResultsOldestFirst().map { it.summary }
        )
    }

    @Test
    fun `entries from before timestamps end with the result that was made last`() {
        val summary = HistorySummary(
            title = "t",
            type = SummaryType.ARTICLE,
            length = SummaryLength.SHORT,
            lengthResults = mapOf(
                SummaryLength.LONG to result("long", SummaryLength.LONG),
                SummaryLength.SHORT to result("short", SummaryLength.SHORT),
            ),
        )

        assertEquals(listOf("long", "short"), summary.allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `a single result stays single`() {
        val summary = HistorySummary(
            title = "t",
            type = SummaryType.ARTICLE,
            length = SummaryLength.MEDIUM,
            lengthResults = mapOf(SummaryLength.MEDIUM to result("only")),
        )

        assertEquals(listOf("only"), summary.allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `variant keys list each profile once`() {
        val summary = HistorySummary(
            title = "t",
            type = SummaryType.ARTICLE,
            lengthResults = mapOf(SummaryLength.MEDIUM to result("a", profileId = "quick_brief")),
            alternatives = listOf(result("b"), result("c", profileId = "quick_brief")),
        )

        assertEquals(" quick_brief default ", summary.variantKeys())
        assertEquals("", HistorySummary(title = "t", type = SummaryType.ARTICLE).variantKeys())
    }

    private fun item(
        current: Map<SummaryLength, HistoryLengthResult>,
        alternatives: List<HistoryLengthResult> = emptyList(),
        length: SummaryLength = current.keys.first(),
    ) = HistorySummary(
        title = "t",
        type = SummaryType.ARTICLE,
        length = length,
        lengthResults = current,
        alternatives = alternatives,
    )

    @Test
    fun `removing an alternative keeps the current results`() {
        val current = result("current", createdOn = 300L)
        val alternative = result("alt", profileId = "a", createdOn = 100L)

        val updated = item(mapOf(SummaryLength.MEDIUM to current), listOf(alternative)).withoutResult(alternative)!!

        assertEquals(mapOf(SummaryLength.MEDIUM to current), updated.lengthResults)
        assertTrue(updated.alternatives.isEmpty())
    }

    @Test
    fun `removing the current result promotes the newest alternative of that length`() {
        val current = result("current", createdOn = 300L)
        val older = result("older", profileId = "a", createdOn = 100L)
        val newer = result("newer", profileId = "b", createdOn = 200L)

        val updated = item(mapOf(SummaryLength.MEDIUM to current), listOf(older, newer)).withoutResult(current)!!

        assertEquals("newer", updated.lengthResults.getValue(SummaryLength.MEDIUM).summary)
        assertEquals(listOf(older), updated.alternatives)
    }

    @Test
    fun `removing the last result of a length moves the entry to another length`() {
        val short = result("short", SummaryLength.SHORT, createdOn = 100L)
        val long = result("long", SummaryLength.LONG, createdOn = 200L)

        val updated = item(
            mapOf(SummaryLength.SHORT to short, SummaryLength.LONG to long),
            length = SummaryLength.LONG,
        ).withoutResult(long)!!

        assertEquals(SummaryLength.SHORT, updated.length)
        assertEquals(setOf(SummaryLength.SHORT), updated.lengthResults.keys)
    }

    @Test
    fun `removing the only result leaves nothing and an unknown result changes nothing`() {
        val only = result("only")
        val summary = item(mapOf(SummaryLength.MEDIUM to only))

        assertNull(summary.withoutResult(only))
        assertEquals(summary, summary.withoutResult(result("not stored")))
    }
}
