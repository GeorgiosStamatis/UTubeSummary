package io.github.utubesummary.exception

import ai.koog.agents.core.agent.exception.AIAgentMaxNumberOfIterationsReachedException
import ai.koog.prompt.executor.clients.LLMClientException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.github.utubesummary.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SummaryExceptionTest {

    @Test
    fun `test network exceptions map to NoInternetException`() {
        val unknownHost = UnknownHostException("Unable to resolve host")
        assertTrue(unknownHost.toSummaryException() is SummaryException.NoInternetException)

        val timeout = ConnectTimeoutException("Connection timed out")
        assertTrue(timeout.toSummaryException() is SummaryException.NoInternetException)

        val wrapped = RuntimeException("Wrapper", UnknownHostException("nested"))
        assertTrue(wrapped.toSummaryException() is SummaryException.NoInternetException)
    }

    @Test
    fun `a dropped connection maps to ConnectionLostException`() {
        val reset = SocketException("Connection reset")
        assertTrue(reset.toSummaryException() is SummaryException.ConnectionLostException)

        val wrapped = RuntimeException("Request failed", IOException("Software caused connection abort"))
        assertTrue(wrapped.toSummaryException() is SummaryException.ConnectionLostException)

        val silent = SocketTimeoutException("Socket timeout has expired")
        assertTrue(silent.toSummaryException() is SummaryException.ConnectionLostException)

        assertEquals(R.string.connectionLost, SummaryException.ConnectionLostException().getUserMessageResId())
    }

    @Test
    fun `a wrapped socket closed message maps to ConnectionLostException`() {
        val wrapped = RuntimeException("Error from client: OpenRouterLLMClient\nSocket closed")

        assertTrue(wrapped.toSummaryException() is SummaryException.ConnectionLostException)
    }

    @Test
    fun `a server answer that mentions a closed connection is not a dropped connection`() {
        val serverError = RuntimeException(
            "Error from client: OpenRouterLLMClient\nStatus code: 502\nError body:\n{\"error\":{\"message\":\"upstream connection closed\"}}"
        )

        assertTrue(serverError.toSummaryException() !is SummaryException.ConnectionLostException)
    }

    @Test
    fun `test agent max iterations maps to TooLongException`() {
        val iterationEx = AIAgentMaxNumberOfIterationsReachedException(10)
        assertTrue(iterationEx.toSummaryException() is SummaryException.TooLongException)
    }

    @Test
    fun `test LLMClientException maps 401 to IncorrectKeyException`() {
        val clientEx = LLMClientException("Error from client: 401 Unauthorized")
        val result = clientEx.toSummaryException()
        assertTrue(result is SummaryException.IncorrectKeyException)
        assertEquals(R.string.incorrectKeyOpenSource, result.getUserMessageResId("test-key"))
        assertEquals(R.string.incorrectKeyOpenSource, result.getUserMessageResId(null))
    }

    @Test
    fun `test OpenRouter 403 model restriction maps to AccessDeniedException with clean message`() {
        val rawError = """
            Error from client: OpenRouterLLMClient
            Error from client: OpenRouterLLMClient
            Status code: -1
            Error body:
            {"error":{"message":"thinkingmachines/inkling:free is only available on agentic harnesses. Try plugging it into a coding agent or productivity app listed on https://openrouter.ai/apps","code":403,"metadata":{"routing_funnel":[{"step":"Initial Endpoints","endpoint_count":1}],"failed_routing_step":"Gate Free Endpoints by Agentic Harness"}}}
        """.trimIndent()
        val clientEx = LLMClientException(rawError)
        val result = clientEx.toSummaryException()

        assertTrue(result is SummaryException.AccessDeniedException)
        val accessDenied = result as SummaryException.AccessDeniedException
        assertEquals(403, accessDenied.statusCode)
        assertEquals(
            "thinkingmachines/inkling:free is only available on agentic harnesses. Try plugging it into a coding agent or productivity app listed on https://openrouter.ai/apps",
            accessDenied.getUserFriendlyMessage()
        )
        assertEquals(R.string.access_denied, accessDenied.getUserMessageResId())
    }

    @Test
    fun `test Anthropic 404 maps to ModelNotFoundException`() {
        val rawError = """
            Error from client: AnthropicLLMClient
            Status code: 404
            Error body:
            {"type":"error","error":{"type":"not_found_error","message":"model: claude-non-existent not found"}}
        """.trimIndent()
        val clientEx = LLMClientException(rawError)
        val result = clientEx.toSummaryException()

        assertTrue(result is SummaryException.ModelNotFoundException)
        assertEquals("model: claude-non-existent not found", result.getUserFriendlyMessage())
        assertEquals(R.string.model_not_found, result.getUserMessageResId())
    }

    @Test
    fun `test HTTP 503 maps to LlmServerException`() {
        val rawError = """
            Error from client: MistralLLMClient
            Status code: 503
            Error body:
            Service Unavailable
        """.trimIndent()
        val clientEx = LLMClientException(rawError)
        val result = clientEx.toSummaryException()

        assertTrue(result is SummaryException.LlmServerException)
        val serverEx = result as SummaryException.LlmServerException
        assertEquals(503, serverEx.statusCode)
        assertEquals("Service Unavailable", serverEx.getUserFriendlyMessage())
        assertEquals(R.string.server_error, serverEx.getUserMessageResId())
    }

    @Test
    fun `test LLMClientException maps 429 to RateLimitException`() {
        val clientEx =
            LLMClientException("Error from client: 429 Too Many Requests: quota exceeded")
        val result = clientEx.toSummaryException()
        assertTrue(result is SummaryException.RateLimitException)
        assertEquals(R.string.rateLimit, result.getUserMessageResId())
    }

    @Test
    fun `test LLMClientException maps context length exceeded to ContextLengthException`() {
        val clientEx = LLMClientException("context_length_exceeded: maximum context length is 8192")
        val result = clientEx.toSummaryException()
        assertTrue(result is SummaryException.ContextLengthException)
        assertEquals(R.string.contextTooLong, result.getUserMessageResId())
    }

    @Test
    fun `test existing SummaryException is preserved`() {
        val noKey = SummaryException.NoKeyException()
        assertEquals(noKey, noKey.toSummaryException())
    }

    @Test
    fun `test resolveUserErrorMessage prioritizes userFriendlyMessage`() {
        val ex = SummaryException.AccessDeniedException(detail = "Custom restriction reason")
        val resolved = ex.resolveUserErrorMessage { "String-$it" }
        assertEquals("Custom restriction reason", resolved)
    }

    @Test
    fun `test resolveUserErrorMessage falls back to stringResolver`() {
        val ex = SummaryException.NoInternetException()
        val resolved = ex.resolveUserErrorMessage { resId ->
            if (resId == R.string.noInternet) "No Internet" else "Other"
        }
        assertEquals("No Internet", resolved)
    }

    @Test
    fun `test resolveUserErrorMessage with generic exception`() {
        val ex = RuntimeException("A generic failure")
        val resolved = ex.resolveUserErrorMessage { "String-$it" }
        assertEquals("A generic failure", resolved)
    }

    @Test
    fun `context window errors map to ContextLengthException with a model hint`() {
        listOf(
            """Error from client: OpenAILLMClient
Status code: 400
Error body:
{"error":{"message":"This model's maximum context length is 128000 tokens.","type":"invalid_request_error","code":"context_length_exceeded"}}""",
            "Error from client: AnthropicLLMClient Status code: 400 prompt is too long: 250000 tokens > 200000 maximum",
            "Error from client: GoogleLLMClient Status code: 400 The input token count exceeds the maximum number of tokens allowed",
        ).forEach { message ->
            val result = LLMClientException(message).toSummaryException()
            assertTrue(result is SummaryException.ContextLengthException, message)
            assertEquals(R.string.contextTooLong, result.getUserMessageResId(null))
        }
    }

    @Test
    fun `a request that is too big for the tokens per minute limit is a context length error, not a rate limit`() {
        val message = "Error from client: OpenAILLMClient Status code: 429 Request too large for gpt-4o in organization " +
            "org-x on tokens per min (TPM): Limit 30000, Requested 45000. The input or output tokens must be reduced."

        val result = LLMClientException(message).toSummaryException()

        assertTrue(result is SummaryException.ContextLengthException)
    }

    @Test
    fun `an ordinary rate limit stays a rate limit`() {
        val result = LLMClientException("Error from client: Status code: 429 Rate limit reached for requests").toSummaryException()

        assertTrue(result is SummaryException.RateLimitException)
    }

    @Test
    fun `a 413 payload too large is a context length error`() {
        val result = LLMClientException("Error from client: Status code: 413 Payload Too Large").toSummaryException()

        assertTrue(result is SummaryException.ContextLengthException)
    }

    @Test
    fun `numbers and keywords in plain text are not mistaken for provider errors`() {
        val result = RuntimeException("Processed 404 pages and 500 items within the quota").toSummaryException()

        assertTrue(result !is SummaryException.ModelNotFoundException)
        assertTrue(result !is SummaryException.LlmServerException)
        assertTrue(result !is SummaryException.RateLimitException)
        assertTrue(result !is SummaryException.ContextLengthException)
    }

    @Test
    fun `a real server error is still recognised`() {
        val result = LLMClientException("Error from client: Status code: 503 Service Unavailable").toSummaryException()

        assertTrue(result is SummaryException.LlmServerException)
    }

    @Test
    fun `a file that cannot be opened any more gets its own message`() {
        listOf(
            java.io.FileNotFoundException("gone"),
            SecurityException("permission denied"),
            RuntimeException("wrapper", java.io.FileNotFoundException("nested")),
        ).forEach { error ->
            val result = error.toSummaryException()

            assertTrue(result is SummaryException.FileUnavailableException, error.toString())
            assertEquals(R.string.fileUnavailable, result.getUserMessageResId(null))
        }
    }

    @Test
    fun `an upstream provider error shows its reason to the user`() {
        val error = RuntimeException(
            """
            Error from client: OpenRouterLLMClient
            Status code: 400
            Error body:
            {"error":{"message":"Provider returned error","code":400,"metadata":{"raw":"{\"detail\":\"DEGRADED function cannot be invoked\"}","provider_name":"Nvidia"}}}
            """.trimIndent()
        )

        val summaryException = error.toSummaryException()

        assertEquals("Nvidia: DEGRADED function cannot be invoked", summaryException.getUserFriendlyMessage())
    }
}
