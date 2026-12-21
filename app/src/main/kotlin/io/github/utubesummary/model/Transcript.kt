package io.github.utubesummary.model

/** The text of a video, article or document as it was read for a summary, with what is known about its source. */
data class Transcript(
    val title: String,
    val author: String,
    val link: String?,
    val languageCode: String?,
    val text: String,
    /** The saved text reached its size limit, so its end is missing. */
    val textCut: Boolean = false,
)

/** The transcript as a Markdown document: title, a line about the source, then the text. */
fun Transcript.toMarkdown(): String = buildString {
    appendLine("# ${title.trim().ifEmpty { "Transcript" }} (transcript)")

    val details = listOfNotNull(
        author.takeIf { it.isNotBlank() && it != "Unknown" }?.let { "By ${it.trim()}" },
        link?.takeIf { it.isNotBlank() }?.let { "Source: ${it.trim()}" },
        languageCode?.takeIf { it.isNotBlank() }?.let { "Language: ${it.trim()}" },
    )
    if (details.isNotEmpty()) {
        appendLine()
        appendLine(details.joinToString(" · "))
    }
    if (textCut) {
        appendLine()
        appendLine("_The saved text was cut at its size limit: the end is missing._")
    }
    appendLine()
    appendLine("## Transcript")
    appendLine()
    appendLine(text.trim())
}.trim()
