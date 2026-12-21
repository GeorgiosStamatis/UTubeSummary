package io.github.utubesummary.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SummarySourceLogNameTest {

    @Test
    fun `every source has a fixed name for the logs`() {
        assertEquals("Video", SummarySource.Video("https://youtu.be/x").logName())
        assertEquals("Article", SummarySource.Article("https://example.com").logName())
        assertEquals("Text", SummarySource.Text("hello").logName())
        assertEquals("Document", SummarySource.Document("a.pdf", "content://x").logName())
        assertEquals("None", SummarySource.None.logName())
        assertEquals(
            "Extracted(Video)",
            SummarySource.Extracted(SummarySource.Video("https://youtu.be/x"), ExtractedContent(content = "t")).logName(),
        )
    }
}
