package io.github.utubesummary.llm

import ai.koog.prompt.executor.clients.LLMClientException
import io.github.utubesummary.exception.SummaryException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketException

class RetryOnceIfDroppedTest {

    private fun dropped() = LLMClientException("OpenRouterLLMClient", "Socket closed", SocketException("Socket closed"))

    @Test
    fun `a request that works is run once`() = runTest {
        var calls = 0

        val result = retryOnceIfDropped("Test") { calls++; "ok" }

        assertEquals("ok", result)
        assertEquals(1, calls)
    }

    @Test
    fun `a dropped connection is tried once more and the second answer is used`() = runTest {
        var calls = 0
        val retried = mutableListOf<Int>()

        val result = retryOnceIfDropped("Test", onRetry = { retried += it }) {
            if (++calls == 1) throw dropped()
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(2, calls)
        assertEquals(1, retried.size)
    }

    @Test
    fun `a second dropped connection ends with a connection lost error that names both tries`() = runTest {
        var calls = 0

        val error = assertThrows(SummaryException.ConnectionLostException::class.java) {
            kotlinx.coroutines.runBlocking { retryOnceIfDropped("Test") { calls++; throw dropped() } }
        }

        assertEquals(2, calls)
        assertTrue(error.technicalDetails.orEmpty().contains("dropped after"))
        assertTrue(error.technicalDetails.orEmpty().contains("Socket closed"))
    }

    @Test
    fun `an error that is not a dropped connection is not retried`() = runTest {
        var calls = 0

        val error = assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { retryOnceIfDropped("Test") { calls++; throw IllegalStateException("boom") } }
        }

        assertEquals("boom", error.message)
        assertEquals(1, calls)
    }

    @Test
    fun `an answer with an http status is not retried`() = runTest {
        var calls = 0

        assertThrows(LLMClientException::class.java) {
            kotlinx.coroutines.runBlocking {
                retryOnceIfDropped("Test") { calls++; throw LLMClientException("OpenRouterLLMClient", "Status code: 429 rate limited", IOException("x")) }
            }
        }

        assertEquals(1, calls)
    }

    @Test
    fun `a cancel is passed on and not retried`() = runTest {
        var calls = 0

        assertThrows(CancellationException::class.java) {
            kotlinx.coroutines.runBlocking { retryOnceIfDropped("Test") { calls++; throw CancellationException("stop") } }
        }

        assertEquals(1, calls)
    }

    @Test
    fun `the error chain is written with class and message of every level`() {
        val text = dropped().describeChain()

        assertTrue(text.startsWith("LLMClientException: "), text)
        assertTrue(text.contains("SocketException: Socket closed"), text)
    }
}
