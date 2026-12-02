package io.github.utubesummary.model

import java.text.Normalizer

private val combiningMarks = Regex("\\p{Mn}+")

/**
 * The text as the History search compares it: lower case (in every script), without accents (`é` is `e`, the
 * Greek `ά` is `α`) and with one kind of sigma. A search for `ελλαδα` finds `Ελλάδα`, and `cafe` finds `café`.
 */
fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace('ς', 'σ')

/**
 * What the History search looks at for this entry, normalized: the title, the author and, for every summary, its
 * text, overview, key points and tags. Stored with the entry so a search does not have to read the big columns.
 */
fun HistorySummary.searchText(): String {
    val parts = mutableListOf(title, author)
    for (result in allResultsOldestFirst()) {
        parts += result.summary
        result.overview?.let { parts += it }
        parts += result.keyPoints
        parts += result.tags
    }
    return normalizeForSearch(parts.filter { it.isNotBlank() }.joinToString(" "))
}
