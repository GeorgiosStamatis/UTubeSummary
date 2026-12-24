package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.QuestionDeletion
import io.github.utubesummary.model.canonicalEntryKey
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.latestOnly
import io.github.utubesummary.model.latestResult
import io.github.utubesummary.model.newQuestionId
import java.util.IdentityHashMap

/** What a restore changes in this device's History. */
data class RestorePlan(
    /** The snapshot's entries, to write as they are. */
    val upserts: List<HistorySummary>,
    /** Ids of the current entries that the restore replaces or removes. */
    val deleteIds: List<String>,
    /** Deletions to remember, so the other devices drop what the snapshot does not hold. */
    val deletions: List<HistoryDeletion>,
)

/**
 * Plans a restore that makes this device's History equal to [snapshot] and lets the other devices follow.
 *
 * The merge keeps the newer of two summaries and a deletion only removes what is older than itself, so the
 * restore works in time: every current entry gets a deletion at [now], and every restored summary and pin is
 * given a time after [now] (in its original order). What was made before [now], here and in the other
 * devices' files, is then removed at the next merge; the restored data and anything made after the restore
 * survive. Entries without a link or text are not synced and are left alone.
 */
fun planRestore(current: List<HistorySummary>, snapshot: List<HistorySummary>, now: Long): RestorePlan {
    val currentByKey = current.filter { historyEntryKey(it) != null }.groupBy { historyEntryKey(it)!! }
    val deletions = currentByKey.keys.sorted().map { HistoryDeletion(entryKey = it, deletedAt = now) }

    var stamp = now
    val upserts = mutableListOf<HistorySummary>()
    val kept = mutableSetOf<String>()
    // An entry keeps one summary: an older snapshot with several is cut to the newest.
    val oldestFirst = snapshot.filter { historyEntryKey(it) != null }
        .map { it.latestOnly() }
        .groupBy { historyEntryKey(it)!! }
        // Entries of one video under different links: the one holding the newest summary stays.
        .values.map { copies -> copies.maxWith(compareBy { it.latestResult()?.createdOn ?: 0L }) }
        .sortedBy { it.createdOn }
    for (entry in oldestFirst) {
        val key = historyEntryKey(entry)!!
        if (!kept.add(key)) continue

        val restamped = IdentityHashMap<HistoryLengthResult, HistoryLengthResult>()
        for (result in entry.allResultsOldestFirst()) restamped[result] = result.copy(createdOn = ++stamp)
        val reusedId = currentByKey[key]?.first()?.id
        upserts += entry.copy(
            id = reusedId ?: entry.id,
            createdOn = stamp,
            lengthResults = entry.lengthResults.mapValues { restamped.getValue(it.value) },
            alternatives = entry.alternatives.map { restamped.getValue(it) },
            pinnedAt = ++stamp,
        )
    }

    val reusedIds = upserts.map { it.id }.toSet()
    val deleteIds = currentByKey.values.flatten().map { it.id }.filter { it !in reusedIds }
    return RestorePlan(upserts, deleteIds, deletions)
}

/** What a restore changes in the questions of this device. */
data class QuestionRestorePlan(
    /** The snapshot's questions, to write: new ids, dated after the restore. */
    val upserts: List<HistoryQuestion>,
    /** Ids of the current questions, which the restore removes. */
    val deleteIds: List<String>,
    /** Deletions to remember, so the other devices drop the current questions too. */
    val deletions: List<QuestionDeletion>,
)

/**
 * Plans the questions of a restore (the same idea as [planRestore]): every current question is deleted at [now] (a
 * question deletion is final), and every question of the snapshot is written again with a **new id**, so that an
 * older deletion of its old id cannot remove it, and a time after [now] in its original order, so the other devices
 * take it over when they merge. The deletion of the entries at [now] removes what the other devices hold of the old ones.
 */
fun planQuestionRestore(current: List<HistoryQuestion>, snapshot: List<HistoryQuestion>, now: Long): QuestionRestorePlan {
    val deletions = current.map { QuestionDeletion(id = it.id, entryKey = it.entryKey, deletedAt = now) }
    var stamp = now
    val upserts = snapshot
        .map { it.copy(entryKey = canonicalEntryKey(it.entryKey)) }
        .sortedWith(compareBy<HistoryQuestion>({ it.askedAt }, { it.entryKey }, { it.id }))
        .map { it.copy(id = newQuestionId(), askedAt = ++stamp) }
    return QuestionRestorePlan(upserts, current.map { it.id }, deletions)
}
