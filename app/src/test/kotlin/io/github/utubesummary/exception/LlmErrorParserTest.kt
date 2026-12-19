package io.github.utubesummary.exception

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LlmErrorParserTest {

    @Test
    fun `test parse OpenRouter nested error JSON with negative client status code`() {
        val raw = """
            Error from client: OpenRouterLLMClient
            Error from client: OpenRouterLLMClient
            Status code: -1
            Error body:
            {"error":{"message":"thinkingmachines/inkling:free is only available on agentic harnesses. Try plugging it into a coding agent or productivity app listed on https://openrouter.ai/apps","code":403,"metadata":{"routing_funnel":[{"step":"Initial Endpoints","endpoint_count":1}],"failed_routing_step":"Gate Free Endpoints by Agentic Harness"}}}
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)
        assertEquals(403, parsed.statusCode)
        assertEquals("403", parsed.errorCode)
        assertEquals(
            "thinkingmachines/inkling:free is only available on agentic harnesses. Try plugging it into a coding agent or productivity app listed on https://openrouter.ai/apps",
            parsed.cleanMessage
        )
    }

    @Test
    fun `test parse OpenAI standard error format`() {
        val raw = """
            Error from client: OpenAILLMClient
            Status code: 401
            Error body:
            {"error":{"message":"Incorrect API key provided: sk-proj-***. You can find your API key at https://platform.openai.com/account/api-keys.","type":"invalid_request_error","param":null,"code":"invalid_api_key"}}
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)
        assertEquals(401, parsed.statusCode)
        assertEquals("invalid_api_key", parsed.errorCode)
        assertEquals(
            "Incorrect API key provided: sk-proj-***. You can find your API key at https://platform.openai.com/account/api-keys.",
            parsed.cleanMessage
        )
    }

    @Test
    fun `test parse Anthropic error format`() {
        val raw = """
            Error from client: AnthropicLLMClient
            Status code: 404
            Error body:
            {"type":"error","error":{"type":"not_found_error","message":"model: claude-3-unknown not found"}}
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)
        assertEquals(404, parsed.statusCode)
        assertEquals("not_found_error", parsed.errorCode)
        assertEquals("model: claude-3-unknown not found", parsed.cleanMessage)
    }

    @Test
    fun `test parse Gemini error format`() {
        val raw = """
            Error from client: GeminiLLMClient
            Status code: 400
            Error body:
            {"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)
        assertEquals(400, parsed.statusCode)
        assertEquals("400", parsed.errorCode)
        assertEquals("API key not valid. Please pass a valid API key.", parsed.cleanMessage)
    }

    @Test
    fun `test parse plaintext error without JSON`() {
        val raw = """
            Error from client: OllamaLLMClient
            Status code: 404
            Error body:
            model 'llama2' not found, try pulling it first
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)
        assertEquals(404, parsed.statusCode)
        assertEquals("model 'llama2' not found, try pulling it first", parsed.cleanMessage)
    }

    @Test
    fun `test parse empty or blank string`() {
        val parsed = LlmErrorParser.parse("")
        assertNull(parsed.statusCode)
        assertNull(parsed.cleanMessage)
    }

    @Test
    fun `a bare number in free text is not a status code`() {
        assertNull(LlmErrorParser.parse("Processed 500 items").statusCode)
    }

    @Test
    fun `a bare number counts when the message is shaped like an HTTP error`() {
        assertEquals(503, LlmErrorParser.parse("HTTP error 503 from upstream").statusCode)
    }

    @Test
    fun `a generic router error shows the reason of the hosting provider`() {
        val raw = """
            Error from client: OpenRouterLLMClient
            Status code: 400
            Error body:
            {"error":{"message":"Provider returned error","code":400,"metadata":{"raw":"{\"status\":400,\"title\":\"Bad Request\",\"detail\":\"Function id 'abc': DEGRADED function cannot be invoked\"}","provider_name":"Nvidia","is_byok":false}},"user_id":"user_1"}
        """.trimIndent()

        val parsed = LlmErrorParser.parse(raw)

        assertEquals(400, parsed.statusCode)
        assertEquals("Nvidia: Function id 'abc': DEGRADED function cannot be invoked", parsed.cleanMessage)
    }

    @Test
    fun `a generic router error with a plain text reason uses that text`() {
        val raw = """{"error":{"message":"Provider returned error","code":502,"metadata":{"raw":"upstream connect error","provider_name":"Acme"}}}"""

        assertEquals("Acme: upstream connect error", LlmErrorParser.parse(raw).cleanMessage)
    }

    @Test
    fun `a specific message is kept even when metadata has a raw reason`() {
        val raw = """{"error":{"message":"Rate limit reached","code":429,"metadata":{"raw":"{\"detail\":\"other\"}","provider_name":"Acme"}}}"""

        assertEquals("Rate limit reached", LlmErrorParser.parse(raw).cleanMessage)
    }
}
