package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class SyncStatusTest {

    @Test
    fun `a success clears the failures and remembers its time`() {
        val before = UserPreferences(syncFailures = 4, syncLastSuccessTime = 100L, syncNoticeDismissed = true)

        val after = before.withSyncStatus(time = 500L, added = 2, removed = 1, error = "")

        assertEquals(0, after.syncFailures)
        assertEquals(500L, after.syncLastSuccessTime)
        assertEquals(500L, after.syncLastTime)
        assertEquals(2, after.syncLastAdded)
        assertEquals(1, after.syncLastRemoved)
        assertEquals("", after.syncLastError)
        assertFalse(after.syncNoticeDismissed)
    }

    @Test
    fun `a failure counts one more and keeps the time of the last success`() {
        val before = UserPreferences(syncFailures = 1, syncLastSuccessTime = 100L)

        val after = before.withSyncStatus(time = 500L, added = 0, removed = 0, error = "No answer")

        assertEquals(2, after.syncFailures)
        assertEquals(100L, after.syncLastSuccessTime)
        assertEquals(500L, after.syncLastTime)
        assertEquals("No answer", after.syncLastError)
    }

    @Test
    fun `a new failure shows a dismissed notice again`() {
        val dismissed = UserPreferences(syncFailures = 3, syncNoticeDismissed = true)

        assertFalse(dismissed.withSyncStatus(time = 1L, added = 0, removed = 0, error = "x").syncNoticeDismissed)
    }
}
