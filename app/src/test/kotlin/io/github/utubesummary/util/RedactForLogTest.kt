package io.github.utubesummary.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RedactForLogTest {

    @Test
    fun `a link keeps only its host`() {
        val line = "Failed to download transcript from https://www.youtube.com/api/timedtext?v=abc&sig=SECRET&lang=en: 403"

        val result = redactForLog(line)

        assertEquals("Failed to download transcript from https://www.youtube.com/…: 403", result)
    }

    @Test
    fun `a link with a port and a path keeps only the host`() {
        assertEquals(
            "Server at http://192.168.1.5/… did not answer",
            redactForLog("Server at http://192.168.1.5:11434/v1/chat/completions did not answer"),
        )
    }

    @Test
    fun `device addresses keep only the authority`() {
        assertEquals(
            "Cannot open content://com.android.providers.downloads.documents/…",
            redactForLog("Cannot open content://com.android.providers.downloads.documents/document/msf%3A1234/report.pdf"),
        )
        assertEquals("file:///… is gone", redactForLog("file:///storage/emulated/0/Download/x.pdf is gone"))
    }

    @Test
    fun `paths and names of documents and images are hidden`() {
        assertEquals(
            "java.io.FileNotFoundException: <path> (No such file or directory)",
            redactForLog("java.io.FileNotFoundException: /storage/emulated/0/Download/report.pdf (No such file or directory)"),
        )
        assertEquals("Could not read <file>.docx", redactForLog("Could not read Contract.docx"))
        assertEquals("OCR failed for <file>.JPG", redactForLog("OCR failed for IMG_0042.JPG"))
    }

    @Test
    fun `tokens and key parameters are replaced`() {
        assertEquals("Header Authorization: Bearer …", redactForLog("Header Authorization: Bearer abc.DEF-123_xyz"))
        assertEquals("key …", redactForLog("key sk-proj-ABCDEFGHIJKLMNOPQRSTUV"))
        assertEquals("key …", redactForLog("key AIzaSyA1234567890abcdefghijk"))
        assertEquals("request with api_key=… failed", redactForLog("request with api_key=abc123 failed"))
    }

    @Test
    fun `status codes, class names, video ids and attempt names stay`() {
        val line = "Attempt ANDROID_FULL for dQw4w9WgXcQ: Restricted (HTTP 403) from /player, text/html, application/json"

        assertEquals(line, redactForLog(line))
    }

    @Test
    fun `a long text is cut`() {
        val result = redactForLog("Body: " + "x".repeat(2_000))

        assertTrue(result.length <= 604)
        assertTrue(result.endsWith(" …"))
    }

    @Test
    fun `redacting twice gives the same text`() {
        val line = "GET https://example.com/a/b?token=abc from /storage/emulated/0/a/report.pdf with Bearer abc.def"

        val once = redactForLog(line)

        assertEquals(once, redactForLog(once))
        assertFalse(once.contains("token=abc"))
        assertFalse(once.contains("report"))
        assertFalse(once.contains("abc.def"))
    }
}
