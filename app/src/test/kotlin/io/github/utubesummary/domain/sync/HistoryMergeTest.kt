package io.github.utubesummary.domain.sync

import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.model.historyVariantKey
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HistoryMergeTest {

    private val a = "https://example.com/a"
    private val b = "https://example.com/b"

    /** What this device holds after the merge was applied (the way the repository applies it). */
    private fun apply(local: List<HistorySummary>, merge: HistoryMergeResult): List<HistorySummary> {
        val kept = local.filter { it.id !in merge.deleteIds }
        val replaced = kept.filter { old -> merge.upserts.none { it.id == old.id } }
        return replaced + merge.upserts
    }

    private fun merge(
        local: List<HistorySummary>,
        vararg remotes: List<HistorySummary>,
        deletions: List<HistoryDeletion> = emptyList(),
    ) = mergeHistory(local, remotes.toList(), deletions)

    @Test
    fun `an entry only another device has is added`() {
        val remote = syncEntry(a, syncResult("remote", at = 10), id = "remote-id")

        val result = merge(emptyList(), listOf(remote))

        assertEquals(1, result.addedEntries)
        assertEquals(canonical(listOf(remote)), canonical(result.upserts))
    }

    @Test
    fun `an entry only this device has is left alone`() {
        val local = syncEntry(a, syncResult("mine", at = 10), id = "mine")

        val result = merge(listOf(local), listOf(syncEntry(b, syncResult("other", at = 5))))

        assertTrue(result.upserts.none { historyEntryKey(it) == historyEntryKey(local) })
        assertTrue(result.deleteIds.isEmpty())
    }

    @Test
    fun `of the same summary the newer one wins, in either order`() {
        val old = syncEntry(a, syncResult("old", at = 10), id = "x")
        val new = syncEntry(a, syncResult("new", at = 20), id = "y")

        val onOld = apply(listOf(old), merge(listOf(old), listOf(new)))
        val onNew = apply(listOf(new), merge(listOf(new), listOf(old)))

        assertEquals(setOf("new"), onOld.flatMap { it.allResultsOldestFirst() }.map { it.summary }.toSet())
        assertEquals(canonical(onOld), canonical(onNew))
    }

    @Test
    fun `summaries of other profiles are kept side by side`() {
        val mine = syncEntry(a, syncResult("default", at = 10), id = "x")
        val theirs = syncEntry(a, syncResult("brief", at = 20, profile = "quick_brief"), id = "y")

        val merged = apply(listOf(mine), merge(listOf(mine), listOf(theirs))).single()

        assertEquals(listOf("default", "brief"), merged.allResultsOldestFirst().map { it.summary })
        assertEquals("x", merged.id)
        assertEquals("brief", merged.summary)
    }

    @Test
    fun `summaries of different lengths are all current results`() {
        val mine = syncEntry(a, syncResult("short", at = 10, length = SummaryLength.SHORT), id = "x")
        val theirs = syncEntry(a, syncResult("long", at = 20, length = SummaryLength.LONG), id = "y")

        val merged = apply(listOf(mine), merge(listOf(mine), listOf(theirs))).single()

        assertEquals(setOf(SummaryLength.SHORT, SummaryLength.LONG), merged.lengthResults.keys)
        assertTrue(merged.alternatives.isEmpty())
        assertEquals(SummaryLength.LONG, merged.length)
    }

    @Test
    fun `the latest pin or unpin wins`() {
        val pinnedEarly = syncEntry(a, syncResult("t", at = 1), id = "x", pinned = true, pinnedAt = 10)
        val unpinnedLater = syncEntry(a, syncResult("t", at = 1), id = "y", pinned = false, pinnedAt = 20)

        val first = apply(listOf(pinnedEarly), merge(listOf(pinnedEarly), listOf(unpinnedLater))).single()
        val second = apply(listOf(unpinnedLater), merge(listOf(unpinnedLater), listOf(pinnedEarly))).single()

        assertFalse(first.pinned)
        assertEquals(20L, first.pinnedAt)
        assertEquals(canonical(listOf(first)), canonical(listOf(second)))
    }

    @Test
    fun `a deletion removes older summaries and the entry with them`() {
        val local = syncEntry(a, syncResult("old", at = 50), id = "x")
        val deletion = HistoryDeletion(historyEntryKey(local)!!, "", deletedAt = 100)

        val result = merge(listOf(local), deletions = listOf(deletion))

        assertEquals(listOf("x"), result.deleteIds)
        assertEquals(1, result.removedEntries)
    }

    @Test
    fun `a summary made after the deletion brings the entry back with only that summary`() {
        val deletion = HistoryDeletion("link:$a", "", deletedAt = 100)
        val local = syncEntry(a, syncResult("old", at = 50), id = "x")
        val remote = syncEntry(
            a,
            syncResult("old", at = 50),
            syncResult("again", at = 150, profile = "quick_brief"),
            id = "y",
        )

        val merged = apply(listOf(local), merge(listOf(local), listOf(remote), deletions = listOf(deletion))).single()

        assertEquals(listOf("again"), merged.allResultsOldestFirst().map { it.summary })
        assertEquals("x", merged.id)
    }

    @Test
    fun `removing one summary does not touch the others or newer ones`() {
        val variant = historyVariantKey(syncResult("x", at = 1, profile = "quick_brief"))
        val deletion = HistoryDeletion("link:$a", variant, deletedAt = 100)
        val local = syncEntry(
            a,
            syncResult("keep", at = 40),
            syncResult("removed", at = 60, profile = "quick_brief"),
            id = "x",
        )
        val remote = syncEntry(a, syncResult("newer", at = 200, profile = "quick_brief"), id = "y")

        val merged = apply(listOf(local), merge(listOf(local), listOf(remote), deletions = listOf(deletion))).single()

        assertEquals(setOf("keep", "newer"), merged.allResultsOldestFirst().map { it.summary }.toSet())
    }

    @Test
    fun `merging again changes nothing`() {
        val mine = syncEntry(a, syncResult("one", at = 10), id = "x")
        val theirs = listOf(
            syncEntry(a, syncResult("two", at = 20, profile = "quick_brief"), id = "y"),
            syncEntry(b, syncResult("other", at = 5), id = "z"),
        )

        val after = apply(listOf(mine), merge(listOf(mine), theirs))
        val again = merge(after, theirs)

        assertTrue(again.upserts.isEmpty())
        assertTrue(again.deleteIds.isEmpty())
    }

    @Test
    fun `old summaries without a time are not changed by merging with an equal copy`() {
        val old = syncEntry(a, syncResult("old", at = 0), id = "x")
        val copy = syncEntry(a, syncResult("old", at = 0), id = "y")

        val result = merge(listOf(old), listOf(copy))

        assertTrue(result.upserts.isEmpty())
    }

    @Test
    fun `entries without a link or text are never merged or sent`() {
        val local = syncEntry(null, syncResult("mine", at = 5), id = "x", sourceText = null)

        val result = merge(listOf(local), listOf(syncEntry(null, syncResult("theirs", at = 6), id = "y")))

        assertTrue(result.upserts.isEmpty())
        assertTrue(result.deleteIds.isEmpty())
    }

    @Test
    fun `three devices end up with the same History whatever the order of the syncs`() {
        val deleted = syncEntry("https://example.com/gone", syncResult("gone", at = 1), id = "g")
        val deletions = listOf(HistoryDeletion(historyEntryKey(deleted)!!, "", deletedAt = 30))
        val start = listOf(
            listOf(
                syncEntry(a, syncResult("a-v1", at = 10), id = "a1"),
                syncEntry(b, syncResult("b-1", at = 11), id = "b1", pinned = true, pinnedAt = 12),
                deleted.copy(id = "g1"),
            ),
            listOf(
                syncEntry(a, syncResult("a-v2", at = 20), id = "a2"),
                syncEntry("https://example.com/c", syncResult("c", at = 21), id = "c2"),
            ),
            listOf(
                syncEntry(a, syncResult("a-brief", at = 15, profile = "quick_brief"), id = "a3"),
                syncEntry(b, syncResult("b-1", at = 11), id = "b3", pinned = false, pinnedAt = 40),
            ),
        )

        val orders = listOf(
            listOf(0, 1, 2, 0, 1, 2),
            listOf(2, 1, 0, 2, 1, 0),
            listOf(1, 0, 2, 1, 2, 0),
        )
        val outcomes = orders.map { order ->
            val devices = start.map { it.toList() }.toMutableList()
            for (turn in order) {
                val others = devices.filterIndexed { index, _ -> index != turn }
                devices[turn] = apply(devices[turn], mergeHistory(devices[turn], others, deletions))
            }
            // Every device ends in the same state, and it is the same for every order.
            assertEquals(canonical(devices[0]), canonical(devices[1]))
            assertEquals(canonical(devices[1]), canonical(devices[2]))
            canonical(devices[0])
        }

        assertEquals(1, outcomes.toSet().size)
        val result = outcomes.first()
        assertTrue(result.none { it.contains("gone") })
        assertTrue(result.any { it.contains("a-v2") && it.contains("a-brief") && !it.contains("a-v1") })
        assertTrue(result.any { it.contains("link:$b") && it.contains("pin=false@40") })
    }
}
