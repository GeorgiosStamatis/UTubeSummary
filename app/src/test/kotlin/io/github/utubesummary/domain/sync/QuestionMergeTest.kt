package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.QuestionDeletion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuestionMergeTest {

    private val now = 2 * HISTORY_DELETION_RETENTION_MILLIS
    private val key = "video:yt:dQw4w9WgXcQ"
    private val other = "video:yt:aaaaaaaaaaa"
    private val present = setOf(key, other)

    private fun q(id: String, at: Long, entry: String = key, answer: String = "answer $id") =
        HistoryQuestion(id = id, entryKey = entry, question = "question $id", answer = answer, askedAt = at)

    private fun merge(
        local: List<HistoryQuestion> = emptyList(),
        remotes: List<List<HistoryQuestion>> = emptyList(),
        deletions: List<QuestionDeletion> = emptyList(),
        entryDeletions: List<HistoryDeletion> = emptyList(),
        entries: Set<String> = present,
    ) = mergeQuestions(local, remotes, deletions, entryDeletions, entries, now)

    @Test
    fun `questions of all devices are joined by id`() {
        val result = merge(local = listOf(q("a", 10)), remotes = listOf(listOf(q("a", 10), q("b", 20)), listOf(q("c", 30))))

        assertEquals(listOf("a", "b", "c"), result.questions.map { it.id })
    }

    @Test
    fun `two different copies of one question give the same winner on every device`() {
        val older = q("a", 10, answer = "x")
        val newer = q("a", 20, answer = "y")
        val sameTimeLarger = q("a", 20, answer = "z")

        assertEquals("y", merge(local = listOf(older), remotes = listOf(listOf(newer))).questions.single().answer)
        assertEquals("y", merge(local = listOf(newer), remotes = listOf(listOf(older))).questions.single().answer)
        assertEquals("z", merge(local = listOf(newer), remotes = listOf(listOf(sameTimeLarger))).questions.single().answer)
        assertEquals("z", merge(local = listOf(sameTimeLarger), remotes = listOf(listOf(newer))).questions.single().answer)
    }

    @Test
    fun `a deleted question is removed and stays removed`() {
        val deletion = QuestionDeletion("a", key, now - 1_000L)

        val result = merge(local = listOf(q("a", 10), q("b", 20)), remotes = listOf(listOf(q("a", now - 500L))), deletions = listOf(deletion))

        assertEquals(listOf("b"), result.questions.map { it.id })
        assertEquals(listOf(deletion), result.deletions)
    }

    @Test
    fun `the largest time of a question deletion is kept and old ones are forgotten`() {
        val result = merge(
            deletions = listOf(
                QuestionDeletion("a", key, now - 5_000L),
                QuestionDeletion("a", key, now - 2_000L),
                QuestionDeletion("old", key, now - HISTORY_DELETION_RETENTION_MILLIS - 1L),
            ),
        )

        assertEquals(listOf(QuestionDeletion("a", key, now - 2_000L)), result.deletions)
    }

    @Test
    fun `a deletion of the entry removes the questions asked before it and keeps a later one`() {
        val tombstone = HistoryDeletion(entryKey = key, deletedAt = 100L)

        val result = merge(
            local = listOf(q("old", 50), q("same", 100), q("later", 150), q("other", 50, entry = other)),
            entryDeletions = listOf(tombstone),
        )

        assertEquals(setOf("other", "later"), result.questions.map { it.id }.toSet())
    }

    @Test
    fun `a deletion of one summary does not touch the questions`() {
        val result = merge(
            local = listOf(q("a", 50)),
            entryDeletions = listOf(HistoryDeletion(entryKey = key, variantKey = "default||MEDIUM", deletedAt = 100L)),
        )

        assertEquals(listOf("a"), result.questions.map { it.id })
    }

    @Test
    fun `an entry key written by an older version is read as it is now`() {
        val result = merge(
            local = listOf(q("a", 50)),
            entryDeletions = listOf(HistoryDeletion(entryKey = "link:https://youtu.be/dQw4w9WgXcQ?si=x", deletedAt = 100L)),
        )

        assertTrue(result.questions.isEmpty())
    }

    @Test
    fun `a question of an entry that is not here is kept and dropped after a year`() {
        val fresh = q("fresh", now - 1_000L, entry = "video:yt:missingxxxx")
        val stale = q("stale", now - HISTORY_DELETION_RETENTION_MILLIS - 1L, entry = "video:yt:missingxxxx")

        val result = merge(local = listOf(fresh, stale), entries = emptySet())

        assertEquals(listOf("fresh"), result.questions.map { it.id })
    }

    @Test
    fun `the order of the files and a second merge change nothing`() {
        val one = listOf(q("a", 10), q("b", 20, entry = other))
        val two = listOf(q("c", 15), q("a", 10))
        val three = listOf(q("d", 5, answer = "a"), q("d", 5, answer = "b"))
        val deletions = listOf(QuestionDeletion("c", key, now - 10L))

        val first = merge(local = one, remotes = listOf(two, three), deletions = deletions)
        val second = merge(local = three, remotes = listOf(two, one), deletions = deletions)
        val again = merge(local = first.questions, remotes = listOf(two, three), deletions = first.deletions)

        assertEquals(first, second)
        assertEquals(first, again)
    }

    @Test
    fun `questions come in the order of the file`() {
        val result = merge(local = listOf(q("z", 10, entry = other), q("b", 20), q("a", 20), q("c", 5)))

        // The key of "z" sorts before the other key; within a key: time, then id.
        assertEquals(listOf("z", "c", "a", "b"), result.questions.map { it.id })
    }
}
