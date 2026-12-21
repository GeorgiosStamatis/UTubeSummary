package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TranscriptTest {

    @Test
    fun `the Markdown has the title, the source line and the text`() {
        val markdown = Transcript(
            title = "A video",
            author = "Someone",
            link = "https://youtu.be/x",
            languageCode = "en",
            text = "  first line\nsecond line  ",
        ).toMarkdown()

        assertEquals(
            "# A video (transcript)\n\nBy Someone · Source: https://youtu.be/x · Language: en\n\n## Transcript\n\nfirst line\nsecond line",
            markdown,
        )
    }

    @Test
    fun `unknown parts are left out`() {
        val markdown = Transcript(title = "", author = "Unknown", link = null, languageCode = null, text = "words").toMarkdown()

        assertEquals("# Transcript (transcript)\n\n## Transcript\n\nwords", markdown)
    }

    @Test
    fun `a cut text says so`() {
        val markdown = Transcript("T", "A", null, null, "words", textCut = true).toMarkdown()

        assertTrue(markdown.contains("The saved text was cut"))
        assertFalse(Transcript("T", "A", null, null, "words").toMarkdown().contains("was cut"))
    }
}
