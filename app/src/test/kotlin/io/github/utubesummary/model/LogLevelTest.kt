package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LogLevelTest {

    @Test
    fun `a level records its own entries and the more serious ones`() {
        assertTrue(LogLevel.WARNING.records(LogLevel.ERROR))
        assertTrue(LogLevel.WARNING.records(LogLevel.WARNING))
        assertFalse(LogLevel.WARNING.records(LogLevel.INFO))
        assertTrue(LogLevel.DEBUG.records(LogLevel.INFO))
        assertFalse(LogLevel.ERROR.records(LogLevel.WARNING))
    }

    @Test
    fun `a saved name gives the level and an unknown one the fallback`() {
        assertEquals(LogLevel.INFO, LogLevel.fromName("INFO"))
        assertEquals(LogLevel.WARNING, LogLevel.fromName(""))
        assertEquals(LogLevel.ERROR, LogLevel.fromName("nonsense", fallback = LogLevel.ERROR))
    }

    @Test
    fun `the defaults are inside the offered options`() {
        val defaults = UserPreferences()

        assertTrue(defaults.logKeepDays in LOG_KEEP_DAYS_OPTIONS)
        assertTrue(defaults.logKeepMb in LOG_KEEP_MB_OPTIONS)
        assertFalse(defaults.logEnabled)
        assertEquals(LogLevel.WARNING.name, defaults.logLevel)
    }
}
