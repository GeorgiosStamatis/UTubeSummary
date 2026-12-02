package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DatabaseCompactionTest {

    private val pageSize = 4096L

    @Test
    fun `a file without free pages is not compacted`() {
        assertFalse(isCompactionWorthIt(pageCount = 1_000, freePages = 0, pageSize = pageSize))
        assertFalse(isCompactionWorthIt(pageCount = 0, freePages = 0, pageSize = pageSize))
    }

    @Test
    fun `a small share of free pages is left alone`() {
        assertFalse(isCompactionWorthIt(pageCount = 1_000, freePages = 200, pageSize = pageSize))
    }

    @Test
    fun `more than a fifth of the file free is worth compacting`() {
        assertTrue(isCompactionWorthIt(pageCount = 1_000, freePages = 201, pageSize = pageSize))
        assertTrue(isCompactionWorthIt(pageCount = 10, freePages = 3, pageSize = pageSize))
    }

    @Test
    fun `five megabytes of free pages are worth compacting in a big file`() {
        // 5 MB = 1,280 pages of 4 KB; 1,281 free pages of 100,000 are only 1 %.
        assertFalse(isCompactionWorthIt(pageCount = 100_000, freePages = 1_280, pageSize = pageSize))
        assertTrue(isCompactionWorthIt(pageCount = 100_000, freePages = 1_281, pageSize = pageSize))
    }
}
