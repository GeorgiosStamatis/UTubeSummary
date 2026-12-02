package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SearchTextTest {

    @Test
    fun `case does not matter in any script`() {
        assertEquals(normalizeForSearch("Ελλάδα"), normalizeForSearch("ΕΛΛΆΔΑ"))
        assertEquals("привіт", normalizeForSearch("ПРИВІТ"))
        assertEquals("kotlin", normalizeForSearch("KoTLiN"))
    }

    @Test
    fun `accents and tonos are removed`() {
        assertEquals("cafe", normalizeForSearch("café"))
        assertEquals("ελλαδα", normalizeForSearch("Ελλάδα"))
        assertEquals("naive", normalizeForSearch("naïve"))
        assertTrue(normalizeForSearch("Ελλάδα").contains(normalizeForSearch("ελλαδα")))
    }

    @Test
    fun `the final sigma is the same as the other sigma`() {
        assertEquals(normalizeForSearch("Ελλάδας"), normalizeForSearch("ελλαδασ"))
    }

    @Test
    fun `text without letters with marks stays as it is`() {
        assertEquals("100% sure_ok", normalizeForSearch("100% sure_ok"))
        assertEquals("", normalizeForSearch(""))
    }

    private fun result(summary: String, overview: String? = null, keyPoints: List<String> = emptyList(), tags: List<String> = emptyList()) =
        HistoryLengthResult(
            length = SummaryLength.MEDIUM,
            summary = summary,
            overview = overview,
            keyPoints = keyPoints,
            tags = tags,
        )

    @Test
    fun `the search text holds the title, the author and everything of the summary`() {
        val entry = HistorySummary(
            title = "Η Ελλάδα",
            author = "José",
            type = SummaryType.VIDEO,
            length = SummaryLength.MEDIUM,
            lengthResults = mapOf(
                SummaryLength.MEDIUM to result("Το κείμενο", overview = "Σύνοψη", keyPoints = listOf("Πρώτο σημείο"), tags = listOf("Ιστορία")),
            ),
        )

        val text = entry.searchText()

        listOf("η ελλαδα", "jose", "το κειμενο", "συνοψη", "πρωτο σημειο", "ιστορια").forEach {
            assertTrue(text.contains(it), "missing: $it in $text")
        }
    }

    @Test
    fun `every summary of an entry is searchable`() {
        val entry = HistorySummary(
            title = "T",
            type = SummaryType.ARTICLE,
            length = SummaryLength.MEDIUM,
            lengthResults = mapOf(SummaryLength.MEDIUM to result("current text")),
            alternatives = listOf(result("older text")),
        )

        val text = entry.searchText()

        assertTrue(text.contains("current text"))
        assertTrue(text.contains("older text"))
    }
}
