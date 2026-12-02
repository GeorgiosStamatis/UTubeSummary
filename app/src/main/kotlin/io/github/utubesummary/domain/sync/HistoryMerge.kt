package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.canonicalEntryKey
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey

/** What a merge changes in the local History: entries to write and ids to delete. */
data class HistoryMergeResult(
    val upserts: List<HistorySummary>,
    val deleteIds: List<String>,
    /** Entries that were not on this device before. */
    val addedEntries: Int,
    /** Entries removed here because of a deletion made on another device. */
    val removedEntries: Int,
)

/** Total order used to pick between results that are otherwise equal, so the merge never depends on the order of its input. */
private val resultOrder: Comparator<HistoryLengthResult> = compareBy<HistoryLengthResult> { it.createdOn }
    .thenBy { it.summary }
    .thenBy { it.provider.orEmpty() }
    .thenBy { it.model.orEmpty() }
    .thenBy { it.overview.orEmpty() }
    .thenBy { it.keyPoints.joinToString("\u0000") }
    .thenBy { it.tags.joinToString("\u0000") }
    .thenBy { it.profileName.orEmpty() }
    .thenBy { it.sourceFingerprint.orEmpty() }

/**
 * Merges the History of this device ([local]) with the History written by the other devices ([remotes]),
 * taking the remembered [deletions] of every device into account.
 *
 * Rules:
 * - Entries of the same source (see [historyEntryKey]) become one entry; entries without a key are left alone.
 * - A summary is identified by profile, language and length ([historyVariantKey]); of the same one, the
 *   newer wins; different ones are kept side by side.
 * - A deletion removes everything of that entry (or summary) made at or before the time of the deletion;
 *   a summary made later survives and brings the entry back.
 * - The latest pin or unpin wins.
 *
 * The outcome does not depend on the order of [remotes] and merging it again changes nothing. Entries of
 * this device keep their ids. Old entries whose summaries all have time 0 are the one place where the
 * entry's current length is taken from the local entry, because nothing says which was made last.
 */
fun mergeHistory(
    local: List<HistorySummary>,
    remotes: List<List<HistorySummary>>,
    deletions: List<HistoryDeletion>,
): HistoryMergeResult {
    val entryDeletedAt = HashMap<String, Long>()
    val variantDeletedAt = HashMap<Pair<String, String>, Long>()
    for (deletion in deletions) {
        // A deletion written by an older version names the entry by its link as it was; read it as it is now.
        val deletedKey = canonicalEntryKey(deletion.entryKey)
        if (deletion.variantKey.isEmpty()) {
            entryDeletedAt.merge(deletedKey, deletion.deletedAt) { a, b -> maxOf(a, b) }
        } else {
            variantDeletedAt.merge(deletedKey to deletion.variantKey, deletion.deletedAt) { a, b -> maxOf(a, b) }
        }
    }

    val localByKey = local.filter { historyEntryKey(it) != null }.groupBy { historyEntryKey(it)!! }
    val remoteByKey = remotes.flatten().filter { historyEntryKey(it) != null }.groupBy { historyEntryKey(it)!! }

    val upserts = mutableListOf<HistorySummary>()
    val deleteIds = mutableListOf<String>()
    var added = 0
    var removed = 0

    for (key in (localByKey.keys + remoteByKey.keys).sorted()) {
        val localEntries = localByKey[key].orEmpty()
        val remoteEntries = remoteByKey[key].orEmpty()
        val everyEntry = localEntries + remoteEntries

        val allResults = everyEntry.flatMap { it.allResultsOldestFirst() }
        val entryCutoff = entryDeletedAt[key]
        val survivors = dropBareCopies(
            allResults.filter { result ->
                val cutoff = maxOf(
                    entryCutoff ?: Long.MIN_VALUE,
                    variantDeletedAt[key to historyVariantKey(result)] ?: Long.MIN_VALUE,
                )
                result.createdOn > cutoff
            }
        )

        if (survivors.isEmpty()) {
            if (localEntries.isNotEmpty()) {
                deleteIds += localEntries.map { it.id }
                removed++
            }
            continue
        }

        // Nothing from other devices, nothing deleted and no copies to join: leave the entry exactly as it is.
        if (remoteEntries.isEmpty() && localEntries.size <= 1 && survivors.size == allResults.size) continue

        val base = localEntries.firstOrNull()
        val merged = mergeEntry(base, everyEntry, survivors)
        if (base != null && merged == base && localEntries.size == 1) continue

        upserts += merged
        if (base == null) added++
        deleteIds += localEntries.drop(1).map { it.id }
    }
    return HistoryMergeResult(upserts, deleteIds, added, removed)
}

/**
 * Of summaries with the same text keeps only the richest one: a copy that lost its profile and model (made by an
 * import) is the same summary as the full one and must not stay beside it. The choice does not depend on the order.
 */
private fun dropBareCopies(results: List<HistoryLengthResult>): List<HistoryLengthResult> =
    results.groupBy { it.summary.trim() }.values.map { copies -> copies.maxWith(richness) }

private val richness: Comparator<HistoryLengthResult> = compareBy<HistoryLengthResult> { if (it.model != null) 1 else 0 }
    .thenBy { if (it.profileId != null) 1 else 0 }
    .thenBy { if (it.provider != null) 1 else 0 }
    .thenBy { it.createdOn }
    .then(resultOrder)

private fun mergeEntry(
    base: HistorySummary?,
    entries: List<HistorySummary>,
    survivors: List<HistoryLengthResult>,
): HistorySummary {
    // One result per variant: the newest.
    val perVariant = survivors.groupBy { historyVariantKey(it) }.values.map { group -> group.maxWith(resultOrder) }

    // Per length the newest is the current one, the others become alternatives.
    val currentByLength = perVariant.groupBy { it.length }.mapValues { (_, group) -> group.maxWith(resultOrder) }
    val alternatives = (perVariant - currentByLength.values.toSet()).sortedWith(resultOrder)

    // The length shown: the one of the newest summary; with equal times (old entries) the local choice.
    val newest = perVariant.maxWith(resultOrder)
    val tiedLengths = perVariant.filter { it.createdOn == newest.createdOn }.map { it.length }.toSet()
    val length = base?.length?.takeIf { it in tiedLengths && it in currentByLength } ?: newest.length

    // Descriptive fields come from the entry that holds the newest summary (the local one on a tie).
    val source = entries.filter { entry -> entry.allResultsOldestFirst().any { it == newest } }
        .let { holders -> holders.firstOrNull { it === base } ?: holders.firstOrNull() }
        ?: base
        ?: entries.first()
    val title = source.title.ifBlank { entries.firstOrNull { it.title.isNotBlank() }?.title.orEmpty() }
    val author = source.author.ifBlank { entries.firstOrNull { it.author.isNotBlank() }?.author.orEmpty() }

    // The latest pin change wins; with the same time a pin wins over an unpin.
    val pinSource = entries.maxWith(compareBy<HistorySummary> { it.pinnedAt }.thenBy { it.pinned })

    return (base ?: source).copy(
        id = (base ?: source).id,
        title = title,
        author = author,
        createdOn = entries.maxOf { it.createdOn },
        length = length,
        type = source.type,
        subtype = source.subtype,
        sourceLink = source.sourceLink,
        sourceText = source.sourceText,
        lengthResults = currentByLength,
        alternatives = alternatives,
        pinned = pinSource.pinned,
        pinnedAt = pinSource.pinnedAt,
    )
}
