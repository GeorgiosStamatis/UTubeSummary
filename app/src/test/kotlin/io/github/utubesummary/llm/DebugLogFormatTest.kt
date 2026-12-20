package io.github.utubesummary.llm

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DebugLogFormatTest {

    @Test
    fun `a short text is kept whole`() {
        assertEquals("hello", cutForDebugLog("hello", edge = 10))
        assertEquals("a".repeat(20), cutForDebugLog("a".repeat(20), edge = 10))
    }

    @Test
    fun `a long text keeps its start and end and says how much was left out`() {
        val text = "S".repeat(10) + "m".repeat(100) + "E".repeat(10)

        val cut = cutForDebugLog(text, edge = 10)

        assertTrue(cut.startsWith("S".repeat(10)))
        assertTrue(cut.endsWith("E".repeat(10)))
        assertTrue(cut.contains("100 characters left out"))
        assertTrue(cut.length < text.length)
    }
}
