package io.github.utubesummary.model

sealed class SummarySource {
    data class Video(val url: String) : SummarySource()
    data class Article(val url: String) : SummarySource()
    data class Text(val content: String) : SummarySource()
    data class Document(val filename: String, val uri: String) : SummarySource()
    /**
     * [original] whose text was already extracted in an earlier summary of the same input, so it is
     * not downloaded or read again.
     */
    data class Extracted(val original: SummarySource, val content: ExtractedContent) : SummarySource()

    data object None : SummarySource()
}

/** A fixed name for the logs: the class names are changed by the shrinker in release builds. */
fun SummarySource.logName(): String = when (this) {
    is SummarySource.Video -> "Video"
    is SummarySource.Article -> "Article"
    is SummarySource.Text -> "Text"
    is SummarySource.Document -> "Document"
    is SummarySource.Extracted -> "Extracted(${original.logName()})"
    SummarySource.None -> "None"
}
