package io.github.utubesummary.llm

/** How many characters of a long text the debug log keeps at its start and at its end. */
const val DEBUG_LOG_EDGE_CHARS = 2_000

/**
 * [text] for the debug log: short texts as they are; long ones as their first and last [edge] characters with a note
 * of how many were left out, so one transcript does not fill the log.
 */
fun cutForDebugLog(text: String, edge: Int = DEBUG_LOG_EDGE_CHARS): String {
    if (text.length <= edge * 2) return text
    val omitted = text.length - edge * 2
    return text.take(edge) + "\n[... $omitted characters left out ...]\n" + text.takeLast(edge)
}

/** The note the log gives for structured mode: the model is asked for this JSON in addition to the system prompt. */
const val STRUCTURED_SCHEMA_NOTE =
    "Structured mode: besides the system prompt the model is asked for a JSON object (LlmSummaryResponse) with the " +
        "fields title, author, overview (1-2 sentence TL;DR), keyPoints (key bullet points), bodySummary (summary " +
        "body), tags, detectedLanguage, errorReason; the card shows exactly these fields."
