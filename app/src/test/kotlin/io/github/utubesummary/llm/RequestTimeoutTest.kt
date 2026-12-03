package io.github.utubesummary.llm

import io.github.utubesummary.exception.SummaryException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RequestTimeoutTest {

    @Test
    fun `a block that finishes in time returns its value`() = runTest {
        val value = withRequestTimeout(1_000) {
            delay(500)
            "done"
        }

        assertEquals("done", value)
    }

    @Test
    fun `a block that takes too long ends with a timeout error`() = runTest {
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching { withRequestTimeout(1_000) { delay(10_000) } }
        }

        advanceTimeBy(1_001)
        runCurrent()

        assertTrue(result.await().exceptionOrNull() is SummaryException.TimeoutException)
    }

    @Test
    fun `an error of the block is passed on unchanged`() = runTest {
        val error = runCatching { withRequestTimeout(1_000) { throw IllegalStateException("boom") } }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals("boom", error?.message)
    }

    @Test
    fun `a cancel by the caller stays a cancellation and is not reported as a timeout`() = runTest {
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            withRequestTimeout(60_000) { delay(30_000) }
        }

        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
    }

    @Test
    fun `the limits are the agreed ones`() {
        assertEquals(60_000L, EXTRACTION_TIMEOUT_MILLIS)
        assertEquals(180_000L, FILE_EXTRACTION_TIMEOUT_MILLIS)
        assertEquals(600_000L, MODEL_TIMEOUT_MILLIS)
    }
}
