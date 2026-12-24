package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.QuestionDeletion
import io.github.utubesummary.model.canonicalEntryKey

/** What merging the questions gives: the questions this device keeps and the question deletions it remembers. */
data class QuestionMergeResult(
    val questions: List<HistoryQuestion>,
    val deletions: List<QuestionDeletion>,
)

/** Total order used to pick between two copies of one question (they should be equal; every device picks the same). */
private val questionOrder: Comparator<HistoryQuestion> = compareBy<HistoryQuestion> { it.askedAt }
    .thenBy { it.answer }
    .thenBy { it.question }
    .thenBy { it.entryKey }
    .thenBy { it.provider.orEmpty() }
    .thenBy { it.model.orEmpty() }
    .thenBy { it.fromSummary }
    .thenBy { it.shortened }
    .thenBy { it.textCut }

/** Order of the lines in a file: by entry key, then time, then id (docs/SAVED_QUESTIONS.md, section 7.4). */
val questionFileOrder: Comparator<HistoryQuestion> =
    compareBy<HistoryQuestion> { it.entryKey }.thenBy { it.askedAt }.thenBy { it.id }

/**
 * Merges the questions of this device ([local]) with those written by the other devices ([remotes]) (docs/SAVED_QUESTIONS.md,
 * section 7.3):
 * - Questions with the same id are one question; if copies differ the one with the larger `askedAt`, then the larger
 *   answer, wins, so every device chooses the same one.
 * - A question deletion (kept [HISTORY_DELETION_RETENTION_MILLIS]) removes its question for good; the largest
 *   deletion time per id is kept.
 * - A deletion of a whole entry (a [HistoryDeletion] without variant key) removes the questions of that entry asked at
 *   or before it; a question asked later stays. Deletions of one summary do not touch questions.
 * - A question whose entry is not in [presentEntryKeys] is kept (hidden, the entry may arrive later) until it is
 *   older than [HISTORY_DELETION_RETENTION_MILLIS].
 *
 * The outcome does not depend on the order of [remotes] and merging it again changes nothing. [questionDeletions]
 * and [entryDeletions] hold the deletions of this device and of the other devices together.
 */
fun mergeQuestions(
    local: List<HistoryQuestion>,
    remotes: List<List<HistoryQuestion>>,
    questionDeletions: List<QuestionDeletion>,
    entryDeletions: List<HistoryDeletion>,
    presentEntryKeys: Set<String>,
    now: Long,
): QuestionMergeResult {
    val deletionOf = HashMap<String, QuestionDeletion>()
    for (deletion in questionDeletions) {
        if (now - deletion.deletedAt > HISTORY_DELETION_RETENTION_MILLIS) continue
        val read = deletion.copy(entryKey = canonicalEntryKey(deletion.entryKey))
        val known = deletionOf[read.id]
        if (known == null || compareValuesBy(read, known, { it.deletedAt }, { it.entryKey }) > 0) deletionOf[read.id] = read
    }

    val entryCutoff = HashMap<String, Long>()
    for (deletion in entryDeletions) {
        if (deletion.variantKey.isEmpty()) {
            entryCutoff.merge(canonicalEntryKey(deletion.entryKey), deletion.deletedAt) { a, b -> maxOf(a, b) }
        }
    }

    val survivors = (local + remotes.flatten())
        .map { it.copy(entryKey = canonicalEntryKey(it.entryKey)) }
        .groupBy { it.id }
        .mapValues { (_, copies) -> copies.maxWith(questionOrder) }
        .values
        .filter { it.id !in deletionOf }
        .filter { question -> entryCutoff[question.entryKey]?.let { question.askedAt > it } ?: true }
        .filter { question -> question.entryKey in presentEntryKeys || now - question.askedAt <= HISTORY_DELETION_RETENTION_MILLIS }
        .sortedWith(questionFileOrder)

    return QuestionMergeResult(survivors, deletionOf.values.sortedBy { it.id })
}
