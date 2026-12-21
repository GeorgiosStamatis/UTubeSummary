package io.github.utubesummary.ui.component

import io.github.utubesummary.vm.ChatTurn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConversationShareTextTest {

    @Test
    fun `the summary is followed by each answered question`() {
        val text = conversationShareText(
            summaryText = "# Title\n\nThe summary.",
            turns = listOf(
                ChatTurn(question = "Who?", answer = "Someone."),
                ChatTurn(question = "Why?", answer = "Because."),
            ),
        )

        assertEquals(
            "# Title\n\nThe summary.\n\n## Questions\n\n**Q:** Who?\n\nSomeone.\n\n**Q:** Why?\n\nBecause.",
            text,
        )
    }

    @Test
    fun `a question without an answer is left out and no questions means only the summary`() {
        assertEquals(
            "The summary.\n\n## Questions\n\n**Q:** Done?\n\nYes.",
            conversationShareText("The summary.", listOf(ChatTurn("Pending?"), ChatTurn("Done?", answer = "Yes."))),
        )
        assertEquals("The summary.", conversationShareText("The summary.", listOf(ChatTurn("Pending?"))))
    }

    @Test
    fun `the file names are made from the title`() {
        assertEquals("My video - transcript.md", suggestedTranscriptFileName("My: video?"))
        assertEquals("A title - questions.md", suggestedConversationFileName("A title"))
        assertEquals("A title - transcript.md", suggestedTranscriptFileName("A title"))
        assertEquals("summary - transcript.md", suggestedTranscriptFileName(""))
    }
}
