package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TokenEstimateTest {

    @Test
    fun `english text counts about four characters a token`() {
        assertEquals(250, estimateTokens("a".repeat(1_000)))
        assertEquals(0, estimateTokens(""))
    }

    @Test
    fun `greek and other scripts count more tokens for the same length`() {
        val greek = "α".repeat(1_000)

        assertTrue(estimateTokens(greek) > 2 * estimateTokens("a".repeat(1_000)))
        assertEquals(589, estimateTokens(greek))
    }

    @Test
    fun `a text that fits is not cut`() {
        val fitted = fitToTokens("short text", 100)

        assertEquals(FittedText("short text", false), fitted)
    }

    @Test
    fun `a longer text is cut to the budget and keeps its beginning`() {
        val text = "word ".repeat(5_000)

        val fitted = fitToTokens(text, 1_000)

        assertTrue(fitted.cut)
        assertTrue(text.startsWith(fitted.text))
        assertTrue(estimateTokens(fitted.text) <= 1_000)
        assertTrue(estimateTokens(fitted.text) > 900, "it uses most of the budget")
    }

    @Test
    fun `the cut moves back to the end of a line or a sentence when there is one near`() {
        val text = ("A sentence that goes on. ".repeat(200) + "\n").repeat(30)

        val fitted = fitToTokens(text, 1_000)

        assertTrue(fitted.cut)
        assertTrue(fitted.text.endsWith("."), fitted.text.takeLast(20))
    }

    @Test
    fun `a budget of nothing cuts everything`() {
        assertEquals(FittedText("", true), fitToTokens("abc", 0))
        assertEquals(FittedText("", false), fitToTokens("", 0))
    }

    @Test
    fun `the text budget leaves room for the instructions, the earlier exchanges and the answer`() {
        assertEquals(128_000 - 300 - 4_000 - 500, textBudgetTokens(128_000, 500))
        // A tiny window still gets a quarter of itself.
        assertEquals(2_000, textBudgetTokens(8_000, 20_000))
        assertTrue(textBudgetTokens(1_000, 0) >= 250)
    }

    @Test
    fun `a context window can be typed in several ways`() {
        assertEquals(256_000, parseTokenCount("256000"))
        assertEquals(256_000, parseTokenCount("256,000"))
        assertEquals(256_000, parseTokenCount("256k"))
        assertEquals(256_000, parseTokenCount(" 256 K "))
        assertEquals(1_000_000, parseTokenCount("1M"))
        assertEquals(1_500_000, parseTokenCount("1.5m"))
        assertEquals(8_000, parseTokenCount("8k"))
    }

    @Test
    fun `anything that is not a sensible window is refused`() {
        assertNull(parseTokenCount(""))
        assertNull(parseTokenCount("abc"))
        assertNull(parseTokenCount("12 tokens"))
        assertNull(parseTokenCount("-5k"))
        assertNull(parseTokenCount("500"))
        assertNull(parseTokenCount("1000M"))
        assertNull(parseTokenCount("0k"))
    }
}
