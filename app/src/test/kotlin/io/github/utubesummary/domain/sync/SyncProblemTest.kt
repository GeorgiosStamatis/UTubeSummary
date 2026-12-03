package io.github.utubesummary.domain.sync

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncProblemTest {

    private val now = 10 * SYNC_PROBLEM_AFTER_MILLIS
    private val hour = 60 * 60 * 1000L

    private fun show(
        enabled: Boolean = true,
        failures: Int,
        lastSuccessTime: Long,
        dismissed: Boolean = false,
    ) = shouldShowSyncProblem(enabled, failures, lastSuccessTime, dismissed, now)

    @Test
    fun `no failure shows nothing, however old the last success is`() {
        assertFalse(show(failures = 0, lastSuccessTime = 0L))
        assertFalse(show(failures = 0, lastSuccessTime = now - 5 * SYNC_PROBLEM_AFTER_MILLIS))
    }

    @Test
    fun `one or two recent failures show nothing`() {
        assertFalse(show(failures = 1, lastSuccessTime = now - hour))
        assertFalse(show(failures = 2, lastSuccessTime = now - hour))
    }

    @Test
    fun `three failures in a row show the notice`() {
        assertTrue(show(failures = 3, lastSuccessTime = now - hour))
        assertTrue(show(failures = 7, lastSuccessTime = now))
    }

    @Test
    fun `a failure when the last success is a day old shows the notice`() {
        assertTrue(show(failures = 1, lastSuccessTime = now - SYNC_PROBLEM_AFTER_MILLIS))
        assertTrue(show(failures = 1, lastSuccessTime = now - SYNC_PROBLEM_AFTER_MILLIS - 1))
        assertFalse(show(failures = 1, lastSuccessTime = now - SYNC_PROBLEM_AFTER_MILLIS + 1))
    }

    @Test
    fun `a sync that never succeeded and failed once shows the notice`() {
        assertTrue(show(failures = 1, lastSuccessTime = 0L))
    }

    @Test
    fun `a dismissed notice and a sync that is off show nothing`() {
        assertFalse(show(failures = 5, lastSuccessTime = 0L, dismissed = true))
        assertFalse(show(enabled = false, failures = 5, lastSuccessTime = 0L))
    }
}
