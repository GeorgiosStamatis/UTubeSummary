package io.github.utubesummary.model

import io.github.utubesummary.testutil.syncResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HistoryKeysTest {

    @Test
    fun `an entry is identified by its trimmed link`() {
        assertEquals("link:https://example.com/a", historyEntryKey("  https://example.com/a ", null))
        assertEquals(
            historyEntryKey("https://example.com/a", null),
            historyEntryKey(" https://example.com/a", "ignored"),
        )
    }

    @Test
    fun `pasted text is identified by a hash of the trimmed text`() {
        val key = historyEntryKey(null, "  some pasted text ")

        assertEquals(key, historyEntryKey("", "some pasted text"))
        assertNotEquals(key, historyEntryKey(null, "other text"))
        assertTrue(key!!.startsWith("text:"))
        assertEquals("text:".length + 32, key.length)
    }

    @Test
    fun `an entry with neither link nor text has no key`() {
        assertNull(historyEntryKey(null, null))
        assertNull(historyEntryKey("  ", " "))
    }

    @Test
    fun `the variant is profile, language and length`() {
        val base = syncResult("x", at = 1, profile = "quick_brief", language = "fr", length = SummaryLength.SHORT)

        assertEquals("quick_brief|fr|SHORT", historyVariantKey(base))
        assertEquals("default||MEDIUM", historyVariantKey(syncResult("x", at = 1, language = null)))
        assertEquals(
            historyVariantKey(base),
            historyVariantKey(base.copy(summary = "another text", createdOn = 99)),
        )
        assertNotEquals(historyVariantKey(base), historyVariantKey(base.copy(language = "de")))
    }
}
