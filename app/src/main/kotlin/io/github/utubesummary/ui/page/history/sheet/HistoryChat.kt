package io.github.utubesummary.ui.page.history.sheet

import io.github.utubesummary.model.Transcript
import io.github.utubesummary.vm.ChatState

/** The question box of one History entry: its conversation and what the box can do. */
data class HistoryChat(
    val state: ChatState,
    val onAsk: (String) -> Unit,
    val onAnswerFromSummary: (turnIndex: Int) -> Unit,
    val onRetry: (turnIndex: Int) -> Unit,
    val onCopyAnswer: (String) -> Unit,
    /** Deletes a kept question by its id; the screen then offers Undo. */
    val onDeleteQuestion: (id: String) -> Unit = {},
    /** The transcript of the entry (saved, in memory or fetched again); null when it cannot be offered. */
    val loadTranscript: (suspend () -> Result<Transcript>)? = null,
    /** Whether the Transcript chip is shown for the entry (a document needs its saved text); null means yes. */
    val isTranscriptAvailable: (suspend () -> Boolean)? = null,
)
