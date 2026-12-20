package io.github.utubesummary.llm

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KeyPointsTest {

    @Test
    fun `a bullet the model added is removed`() {
        assertEquals("The point", cleanKeyPoint("- The point"))
        assertEquals("The point", cleanKeyPoint("* The point"))
        assertEquals("The point", cleanKeyPoint("  \u2022 The point  "))
    }

    @Test
    fun `text without a bullet and a hyphen inside a word stay as they are`() {
        assertEquals("The point", cleanKeyPoint("The point"))
        assertEquals("Open-source tools", cleanKeyPoint("Open-source tools"))
        assertEquals("-5 degrees", cleanKeyPoint("-5 degrees"))
    }
}
