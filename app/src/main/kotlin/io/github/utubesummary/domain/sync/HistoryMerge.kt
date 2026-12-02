package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.canonicalEntryKey
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey
import io.github.utubesummary.model.newestResultOrder

/** What a merge changes in the local History: entries to write and ids to delete. */
data class HistoryMergeResult(
    val upserts: List<HistorySummary>,
    val deleteIds: List<String>,
    /** Entries that were not on this device before. */
    val addedEntries: Int,
    /** Entries removed here because of a deletion made on another device. */
    val removedEntries: Int,
)

/**
 * Merges the History of this device ([local]) with the History written by the other devices ([remotes]),
 * taking the remembered [deletions] of every device into account.
 *
 * Rules:
 * - Entries of the same source (see [historyEntryKey]) become one entry; entries without a key are left alone.
 * - An entry is one video and keeps one summary: the newest of all the summaries of its copies, whatever
 *   profile, language or length they were made with ([newestResultOrder]).
 * - A deletion removes everything of that entry (or summary) made at or before the time of the deletion;
 *   a summary made later survives and brings the entry back.
 * - The latest pin or unpin wins.
 *
 * The outcome does not depend on the order of [remotes] and merging it again changes nothing. Entries of
 * this device keep their ids.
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
        val survivors = allResults.filter { result ->
            val cutoff = maxOf(
                entryCutoff ?: Long.MIN_VALUE,
                variantDeletedAt[key to historyVariantKey(result)] ?: Long.MIN_VALUE,
            )
            result.createdOn > cutoff
        }

        if (survivors.isEmpty()) {
            if (localEntries.isNotEmpty()) {
                deleteIds += localEntries.map { it.id }
                removed++
            }
            continue
        }

        // An entry is one video with one summary: the newest of all that are left.
        val newest = survivors.maxWith(newestResultOrder)

        val base = localEntries.firstOrNull()
        val merged = mergeEntry(base, everyEntry, newest)
        if (base != null && merged == base && localEntries.size == 1) continue

        upserts += merged
        if (base == null) added++
        deleteIds += localEntries.drop(1).map { it.id }
    }
    return HistoryMergeResult(upserts, deleteIds, added, removed)
}

private fun mergeEntry(
    base: HistorySummary?,
    entries: List<HistorySummary>,
    newest: HistoryLengthResult,
): HistorySummary {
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
        length = newest.length,
        type = source.type,
        subtype = source.subtype,
        sourceLink = source.sourceLink,
        sourceText = source.sourceText,
        lengthResults = mapOf(newest.length to newest),
        alternatives = emptyList(),
        pinned = pinSource.pinned,
        pinnedAt = pinSource.pinnedAt,
    )
}
