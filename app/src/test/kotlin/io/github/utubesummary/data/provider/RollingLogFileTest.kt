package io.github.utubesummary.data.provider

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class RollingLogFileTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun `entries are kept in order`() {
        val log = RollingLogFile(File(dir, "log.txt"), maxChars = 1_000)

        log.append("one\n")
        log.append("two\n")

        assertEquals("one\ntwo\n", log.read())
    }

    @Test
    fun `a missing file reads as empty`() {
        assertEquals("", RollingLogFile(File(dir, "none.txt"), maxChars = 100).read())
    }

    @Test
    fun `only the newest part is kept when the file grows too large`() {
        val log = RollingLogFile(File(dir, "log.txt"), maxChars = 100)

        repeat(20) { index -> log.append("line number $index\n") }

        val text = log.read()
        assertTrue(text.length <= 100, "length ${text.length}")
        assertTrue(text.contains("line number 19"))
        assertFalse(text.contains("line number 0\n"))
        // It starts at the beginning of a line.
        assertTrue(text.startsWith("line number"))
    }

    @Test
    fun `clear deletes the log`() {
        val log = RollingLogFile(File(dir, "log.txt"), maxChars = 100)
        log.append("x\n")

        log.clear()

        assertEquals("", log.read())
    }
}
