package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RestorePlanTest {

    private val now = 10_000L

    @Test
    fun `entries that are not in the snapshot are removed and remembered as deleted`() {
        val current = listOf(
            syncEntry("https://a", syncResult("a", at = 100), id = "cur-a"),
            syncEntry("https://c", syncResult("c", at = 300), id = "cur-c"),
        )
        val snapshot = listOf(syncEntry("https://a", syncResult("a-old", at = 50), id = "snap-a"))

        val plan = planRestore(current, snapshot, now)

        assertEquals(listOf("cur-c"), plan.deleteIds)
        assertEquals(
            listOf(HistoryDeletion("link:https://a", "", now), HistoryDeletion("link:https://c", "", now)),
            plan.deletions,
        )
    }

    @Test
    fun `an entry that is in both keeps the local id`() {
        val current = listOf(syncEntry("https://a", syncResult("new", at = 900), id = "cur-a"))
        val snapshot = listOf(syncEntry("https://a", syncResult("old", at = 100), id = "snap-a"))

        val plan = planRestore(current, snapshot, now)

        assertEquals(listOf("cur-a"), plan.upserts.map { it.id })
        assertEquals("old", plan.upserts.single().summary)
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun `an entry only the snapshot has is added with its own id`() {
        val snapshot = listOf(syncEntry("https://b", syncResult("b", at = 100), id = "snap-b"))

        val plan = planRestore(emptyList(), snapshot, now)

        assertEquals(listOf("snap-b"), plan.upserts.map { it.id })
        assertTrue(plan.deletions.isEmpty())
    }

    @Test
    fun `restored summaries and pins are stamped after the deletion time and keep their order`() {
        val snapshot = listOf(
            syncEntry(
                "https://a",
                syncResult("a-second", at = 200, length = SummaryLength.LONG),
                id = "a",
                pinned = true,
                pinnedAt = 150,
            ),
            syncEntry("https://b", syncResult("b", at = 300), id = "b"),
        )

        val plan = planRestore(emptyList(), snapshot, now)

        val a = plan.upserts.first { it.id == "a" }
        val b = plan.upserts.first { it.id == "b" }
        val aTimes = a.allResultsOldestFirst().map { it.createdOn }
        assertTrue(aTimes.all { it > now }, "every summary is after the deletion time")
        assertEquals(aTimes.sorted(), aTimes)
        assertEquals(listOf("a-second"), a.allResultsOldestFirst().map { it.summary })
        assertTrue(a.pinnedAt > now && b.pinnedAt > now, "pins are restamped too, pinned or not")
        assertTrue(a.pinned)
        assertTrue(b.allResultsOldestFirst().single().createdOn > a.allResultsOldestFirst().last().createdOn)
        assertEquals(aTimes.last(), a.createdOn)
    }

    @Test
    fun `a snapshot entry with several summaries is restored with only the newest`() {
        val snapshot = listOf(
            syncEntry(
                "https://a",
                syncResult("old", at = 100, profile = "p1"),
                syncResult("new", at = 200, profile = "p2"),
                syncResult("long", at = 150, length = SummaryLength.LONG),
                id = "a",
            )
        )

        val restored = planRestore(emptyList(), snapshot, now).upserts.single()

        assertEquals(listOf("new"), restored.allResultsOldestFirst().map { it.summary })
        assertTrue(restored.alternatives.isEmpty())
        assertEquals(setOf(SummaryLength.MEDIUM), restored.lengthResults.keys)
    }

    @Test
    fun `entries without a link or text are not touched`() {
        val local = syncEntry(null, syncResult("note", at = 100), id = "local-only")

        val plan = planRestore(listOf(local), emptyList(), now)

        assertTrue(plan.deleteIds.isEmpty())
        assertTrue(plan.deletions.isEmpty())
    }

    private fun question(id: String, at: Long, entry: String = "video:yt:dQw4w9WgXcQ") =
        HistoryQuestion(id = id, entryKey = entry, question = "question $id", answer = "answer $id", askedAt = at)

    @Test
    fun `a restore deletes every current question and brings the snapshot's back with new ids after the restore time`() {
        val current = listOf(question("0000000000000001", 50), question("0000000000000002", 60))
        val snapshot = listOf(question("0000000000000002", 70), question("00000000000000aa", 20))

        val plan = planQuestionRestore(current, snapshot, now = 1_000L)

        assertEquals(listOf("0000000000000001", "0000000000000002"), plan.deleteIds)
        assertEquals(listOf(1_000L, 1_000L), plan.deletions.map { it.deletedAt })
        assertEquals(current.map { it.id }, plan.deletions.map { it.id })
        // Same content, original order (by time), dated after the restore, other ids than before.
        assertEquals(listOf("question 00000000000000aa", "question 0000000000000002"), plan.upserts.map { it.question })
        assertEquals(listOf(1_001L, 1_002L), plan.upserts.map { it.askedAt })
        assertTrue(plan.upserts.none { it.id in current.map { c -> c.id } + "00000000000000aa" })
        assertTrue(plan.upserts.all { Regex("[0-9a-f]{16}").matches(it.id) })
    }

    @Test
    fun `a restore of a snapshot without questions only deletes the current ones`() {
        val plan = planQuestionRestore(listOf(question("0000000000000001", 50)), emptyList(), now = 1_000L)

        assertTrue(plan.upserts.isEmpty())
        assertEquals(listOf("0000000000000001"), plan.deleteIds)
    }
}
