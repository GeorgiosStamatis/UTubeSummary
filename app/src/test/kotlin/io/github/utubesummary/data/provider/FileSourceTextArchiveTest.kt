package io.github.utubesummary.data.provider

import io.github.utubesummary.domain.provider.MAX_SAVED_TEXT_CHARS
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FileSourceTextArchiveTest {

    @TempDir
    lateinit var folder: File

    private fun archive() = FileSourceTextArchive(File(folder, "texts"))

    @Test
    fun `a saved text can be loaded again, also by a new instance`() = runTest {
        archive().save("link:https://a", "Das Transkript – 日本語")

        assertEquals("Das Transkript – 日本語", archive().load("link:https://a"))
    }

    @Test
    fun `an unknown key has no text`() = runTest {
        assertNull(archive().load("link:https://nothing"))
    }

    @Test
    fun `saving again replaces the text`() = runTest {
        val archive = archive()
        archive.save("k", "old")

        archive.save("k", "new")

        assertEquals("new", archive.load("k"))
        assertEquals(1, archive.usage().count)
    }

    @Test
    fun `a text longer than the limit is cut`() = runTest {
        val archive = archive()

        archive.save("k", "x".repeat(MAX_SAVED_TEXT_CHARS + 500))

        assertEquals(MAX_SAVED_TEXT_CHARS, archive.load("k")!!.length)
    }

    @Test
    fun `delete removes one text`() = runTest {
        val archive = archive()
        archive.save("a", "one")
        archive.save("b", "two")

        archive.delete("a")

        assertNull(archive.load("a"))
        assertEquals("two", archive.load("b"))
    }

    @Test
    fun `keepOnly removes the texts of other keys`() = runTest {
        val archive = archive()
        archive.save("a", "one")
        archive.save("b", "two")
        archive.save("c", "three")

        archive.keepOnly(setOf("b"))

        assertNull(archive.load("a"))
        assertEquals("two", archive.load("b"))
        assertNull(archive.load("c"))
    }

    @Test
    fun `clear removes everything and usage counts texts and bytes`() = runTest {
        val archive = archive()
        archive.save("a", "12345")
        archive.save("b", "123")

        val usage = archive.usage()
        assertEquals(2, usage.count)
        assertEquals(8L, usage.bytes)

        archive.clear()
        assertEquals(0, archive.usage().count)
        assertTrue(File(folder, "texts").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `nothing is saved before the first text and usage is empty`() = runTest {
        assertEquals(0, archive().usage().count)
    }

    @Test
    fun `keepOnly removes a stale temporary file and leaves a fresh one`() = runTest {
        val archive = archive()
        archive.save("k", "text")
        val directory = File(folder, "texts")
        val stale = File(directory, "aaa.txt.tmp").apply { writeText("half"); setLastModified(System.currentTimeMillis() - 2 * 60 * 60 * 1000) }
        val fresh = File(directory, "bbb.txt.tmp").apply { writeText("being written") }

        archive.keepOnly(setOf("k"))

        assertTrue(!stale.exists())
        assertTrue(fresh.exists())
        assertEquals("text", archive.load("k"))
    }
}
