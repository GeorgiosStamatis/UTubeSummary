package io.github.utubesummary.model

/** Profile used by a stored result; entries from before profiles existed used the Default one. */
private fun HistoryLengthResult.variantProfile(): String = profileId ?: DEFAULT_PROFILE_ID

/** Two results of the same length are the same variant when profile and language are equal. */
fun isSameVariant(a: HistoryLengthResult, b: HistoryLengthResult): Boolean =
    a.length == b.length && a.variantProfile() == b.variantProfile() && a.language == b.language

/**
 * Which of two results is the newer one: the later time, then the richer one (it names its model and profile),
 * then the content, so the choice does not depend on the order the results are looked at.
 */
val newestResultOrder: Comparator<HistoryLengthResult> = compareBy<HistoryLengthResult> { it.createdOn }
    .thenBy { if (it.model != null) 1 else 0 }
    .thenBy { if (it.profileId != null) 1 else 0 }
    .thenBy { if (it.provider != null) 1 else 0 }
    .thenBy { it.summary }
    .thenBy { it.provider.orEmpty() }
    .thenBy { it.model.orEmpty() }
    .thenBy { it.overview.orEmpty() }
    .thenBy { it.keyPoints.joinToString("\u0000") }
    .thenBy { it.tags.joinToString("\u0000") }
    .thenBy { it.profileName.orEmpty() }
    .thenBy { it.sourceFingerprint.orEmpty() }

/** The summary this entry shows: its newest one (an old entry without times shows the one made last). */
fun HistorySummary.latestResult(): HistoryLengthResult? = allResultsOldestFirst().lastOrNull()

/**
 * This entry with only its newest summary. An entry is one video and keeps one summary, the latest, whatever
 * profile, language or length it was made with; the pin, title and link stay.
 */
fun HistorySummary.latestOnly(): HistorySummary {
    val latest = latestResult() ?: return this
    if (lengthResults.size == 1 && alternatives.isEmpty() && lengthResults[latest.length] == latest && length == latest.length) {
        return this
    }
    return copy(length = latest.length, lengthResults = mapOf(latest.length to latest), alternatives = emptyList())
}

/**
 * Space-delimited profile ids of every result of an item (" default quick_brief "), so the History
 * can be filtered by profile with a simple LIKE query.
 */
fun HistorySummary.variantKeys(): String {
    val ids = (lengthResults.values + alternatives).map { it.variantProfile() }.distinct()
    return if (ids.isEmpty()) "" else ids.joinToString(separator = " ", prefix = " ", postfix = " ")
}

/**
 * This item without [target], or null when no result is left (the item should then be deleted).
 * If the removed result was the current one for its length, the newest remaining result of that
 * length takes its place; the entry's own length follows if its length no longer has a result.
 */
fun HistorySummary.withoutResult(target: HistoryLengthResult): HistorySummary? {
    val all = lengthResults.values + alternatives
    val index = all.indexOf(target)
    if (index < 0) return this
    val remaining = all.toMutableList().apply { removeAt(index) }
    if (remaining.isEmpty()) return null

    val current = linkedMapOf<SummaryLength, HistoryLengthResult>()
    remaining.groupBy { it.length }.forEach { (length, results) ->
        val kept = lengthResults[length]?.takeIf { it in results }
        current[length] = kept ?: results.maxByOrNull { it.createdOn } ?: results.last()
    }
    val newLength = if (current.containsKey(length)) length else remaining.maxByOrNull { it.createdOn }!!.length
    return copy(
        length = newLength,
        lengthResults = current,
        alternatives = remaining.filterNot { it in current.values },
    )
}

/** Videos and web pages can be fetched again; text has nothing to fetch and documents may be gone. */
fun HistorySummary.canBeUpdated(): Boolean =
    (type == SummaryType.VIDEO || type == SummaryType.ARTICLE) && !sourceLink.isNullOrBlank()
