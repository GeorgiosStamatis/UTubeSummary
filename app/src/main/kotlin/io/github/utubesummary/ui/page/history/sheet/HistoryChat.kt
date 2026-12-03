package io.github.utubesummary.ui.page.history.sheet

import io.github.utubesummary.vm.ChatState

/** The question box of one History entry: its conversation and what the box can do. */
data class HistoryChat(
    val state: ChatState,
    val onAsk: (String) -> Unit,
    val onAnswerFromSummary: (turnIndex: Int) -> Unit,
    val onRetry: (turnIndex: Int) -> Unit,
    val onCopyAnswer: (String) -> Unit,
)
