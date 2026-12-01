package io.github.utubesummary.model

/** What a question about a History entry is waiting for. */
enum class HistoryAskPhase {
    /** The text of the entry is being read again from its source. */
    LoadingText,

    /** The AI provider is writing the answer. */
    Answering,
}
