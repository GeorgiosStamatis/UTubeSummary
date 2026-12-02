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

    // --- the same video or page, whatever the form of its link ---

    @Test
    fun `every form of a YouTube link is the same entry`() {
        val id = "dQw4w9WgXcQ"
        val forms = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtu.be/$id?si=AbCdEf",
            "https://m.youtube.com/watch?v=$id&t=42s",
            "https://youtube.com/shorts/$id",
            "  https://www.youtube.com/embed/$id ",
        )

        assertEquals(setOf("video:yt:$id"), forms.map { historyEntryKey(it, null) }.toSet())
    }

    @Test
    fun `two different videos are two entries`() {
        assertNotEquals(
            historyEntryKey("https://youtu.be/dQw4w9WgXcQ", null),
            historyEntryKey("https://youtu.be/aaaaaaaaaaa", null),
        )
    }

    @Test
    fun `a web page is the same entry with or without www, http, a trailing slash, a fragment and tracking parameters`() {
        val plain = historyEntryKey("https://example.com/post", null)

        assertEquals(plain, historyEntryKey("http://www.example.com/post/", null))
        assertEquals(plain, historyEntryKey("https://m.Example.com/post#comments", null))
        assertEquals(plain, historyEntryKey("https://example.com/post?utm_source=x&fbclid=y&si=z", null))
    }

    @Test
    fun `a page with a meaningful parameter or another path is another entry`() {
        assertNotEquals(historyEntryKey("https://example.com/post?id=1", null), historyEntryKey("https://example.com/post?id=2", null))
        assertNotEquals(historyEntryKey("https://example.com/post", null), historyEntryKey("https://example.com/other", null))
        assertEquals(
            "link:https://example.com/post?id=1",
            historyEntryKey("https://example.com/post?utm_medium=a&id=1", null),
        )
    }

    @Test
    fun `a document link of this phone is kept as it is`() {
        assertEquals("link:content://docs/Report.PDF", historyEntryKey("content://docs/Report.PDF", null))
    }

    @Test
    fun `a key written by an older version is read as the key of today`() {
        assertEquals("video:yt:dQw4w9WgXcQ", canonicalEntryKey("link:https://youtu.be/dQw4w9WgXcQ?si=x"))
        assertEquals("link:https://example.com/post", canonicalEntryKey("link:http://www.example.com/post/"))
        val text = historyEntryKey(null, "pasted")!!
        assertEquals(text, canonicalEntryKey(text))
        assertEquals("video:yt:dQw4w9WgXcQ", canonicalEntryKey("video:yt:dQw4w9WgXcQ"))
    }
}
