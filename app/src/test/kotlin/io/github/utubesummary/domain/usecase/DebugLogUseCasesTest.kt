package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.LlmDebugLog
import io.github.utubesummary.domain.provider.TextFileWriter
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DebugLogUseCasesTest {

    private class FakeDebugLog(var text: String = "") : LlmDebugLog {
        override val isEnabled = true
        override fun append(title: String, text: String) {
            this.text += "$title: $text\n"
        }

        override suspend fun readAll() = text
        override suspend fun clear() {
            text = ""
        }
    }

    private class FakeWriter(val fail: Boolean = false) : TextFileWriter {
        var uri: String? = null
        var written: String? = null

        override suspend fun writeText(uriString: String, text: String) {
            if (fail) error("disk full")
            uri = uriString
            written = text
        }
    }

    @Test
    fun `the log is written to the chosen file`() = runTest {
        val log = FakeDebugLog("entry\n")
        val writer = FakeWriter()

        val result = SaveLlmDebugLogUseCase(log, writer)("content://file")

        assertEquals(Result.success(true), result)
        assertEquals("content://file", writer.uri)
        assertEquals("entry\n", writer.written)
    }

    @Test
    fun `an empty log writes no file`() = runTest {
        val writer = FakeWriter()

        val result = SaveLlmDebugLogUseCase(FakeDebugLog(), writer)("content://file")

        assertEquals(Result.success(false), result)
        assertEquals(null, writer.written)
    }

    @Test
    fun `a failing write is reported`() = runTest {
        val result = SaveLlmDebugLogUseCase(FakeDebugLog("entry"), FakeWriter(fail = true))("content://file")

        assertTrue(result.isFailure)
    }

    @Test
    fun `clear empties the log`() = runTest {
        val log = FakeDebugLog("entry")

        ClearLlmDebugLogUseCase(log)()

        assertFalse(log.readAll().isNotEmpty())
    }
}
