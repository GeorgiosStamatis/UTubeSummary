package io.github.utubesummary.ui.component

import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.vm.ChatTurn

/**
 * The text that is shared for a summary: Markdown with the title, author, source link, overview,
 * key points, the summary itself and tags. Empty parts are left out.
 */
fun summaryShareText(summary: SummaryOutput): String = buildString {
    if (summary.title.isNotBlank()) appendLine("# ${summary.title.trim()}")

    val byline = listOfNotNull(
        summary.author.takeIf { it.isNotBlank() }?.let { "By ${it.trim()}" },
        summary.sourceLink?.takeIf { it.isNotBlank() }?.let { "Source: ${it.trim()}" },
    )
    if (byline.isNotEmpty()) {
        appendLine()
        appendLine(byline.joinToString(" · "))
    }

    summary.overview?.takeIf { it.isNotBlank() }?.let {
        appendLine()
        appendLine("> ${it.trim()}")
    }

    if (summary.keyPoints.isNotEmpty()) {
        appendLine()
        summary.keyPoints.forEach { appendLine("- ${it.trim()}") }
    }

    if (summary.summary.isNotBlank()) {
        appendLine()
        appendLine(summary.summary.trim())
    }

    if (summary.tags.isNotEmpty()) {
        appendLine()
        appendLine(summary.tags.joinToString(" ") { "#" + it.trim().replace(' ', '_') })
    }
}.trim()

private val unsafeFileNameChars = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
private const val MAX_FILE_NAME_LENGTH = 80

/** A safe name for the Markdown file of a summary: the title without characters files can't have. */
fun suggestedMarkdownFileName(title: String): String {
    val cleaned = title
        .replace(unsafeFileNameChars, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_FILE_NAME_LENGTH)
        .trim()
        .trimEnd('.')
    return (cleaned.ifEmpty { "summary" }) + ".md"
}


/**
 * The summary and the questions asked about it, as one Markdown text: [summaryText] (see [summaryShareText]), then a
 * "Questions" section with each answered question and its answer. A question without an answer is left out.
 */
fun conversationShareText(summaryText: String, turns: List<ChatTurn>): String = buildString {
    append(summaryText.trim())
    val answered = turns.filter { !it.answer.isNullOrBlank() }
    if (answered.isNotEmpty()) {
        appendLine()
        appendLine()
        appendLine("## Questions")
        answered.forEach { turn ->
            appendLine()
            appendLine("**Q:** ${turn.question.trim()}")
            appendLine()
            appendLine(turn.answer!!.trim())
        }
    }
}.trim()

/** The name of the Markdown file of a transcript: the title, then "transcript". */
fun suggestedTranscriptFileName(title: String): String =
    suggestedMarkdownFileName(title).removeSuffix(".md") + " - transcript.md"

/** The name of the Markdown file of a summary with its questions. */
fun suggestedConversationFileName(title: String): String =
    suggestedMarkdownFileName(title).removeSuffix(".md") + " - questions.md"
