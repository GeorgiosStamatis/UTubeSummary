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
    fun `an entry keeps only the newest summary even when the profile differs`() {
        val mine = syncEntry(a, syncResult("default", at = 10), id = "x")
        val theirs = syncEntry(a, syncResult("brief", at = 20, profile = "quick_brief"), id = "y")

        val merged = apply(listOf(mine), merge(listOf(mine), listOf(theirs))).single()

        assertEquals(listOf("brief"), merged.allResultsOldestFirst().map { it.summary })
        assertEquals("x", merged.id)
        assertEquals("brief", merged.summary)
    }

    @Test
    fun `an entry keeps only the newest summary even when the length differs`() {
        val mine = syncEntry(a, syncResult("short", at = 10, length = SummaryLength.SHORT), id = "x")
        val theirs = syncEntry(a, syncResult("long", at = 20, length = SummaryLength.LONG), id = "y")

        val merged = apply(listOf(mine), merge(listOf(mine), listOf(theirs))).single()

        assertEquals(setOf(SummaryLength.LONG), merged.lengthResults.keys)
        assertTrue(merged.alternatives.isEmpty())
        assertEquals(SummaryLength.LONG, merged.length)
    }

    @Test
    fun `an entry that holds several summaries is cut to the newest at the next merge`() {
        val old = syncEntry(
            a,
            syncResult("first", at = 10),
            syncResult("second", at = 20, profile = "quick_brief"),
            syncResult("third", at = 30, length = SummaryLength.LONG),
            id = "x",
        )

        val merged = apply(listOf(old), merge(listOf(old))).single()

        assertEquals(listOf("third"), merged.allResultsOldestFirst().map { it.summary })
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
    fun `removing one summary does not bring back the others or touch newer ones`() {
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

        assertEquals(listOf("newer"), merged.allResultsOldestFirst().map { it.summary })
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
        assertTrue(result.any { it.contains("a-v2") && !it.contains("a-brief") && !it.contains("a-v1") })
        assertTrue(result.any { it.contains("link:$b") && it.contains("pin=false@40") })
    }

    // --- the same video under different link forms, and bare copies ---

    private val watch = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val short = "https://youtu.be/dQw4w9WgXcQ?si=abc"

    @Test
    fun `the same video under another link form is one entry`() {
        val local = syncEntry(short, syncResult("mine", at = 10, profile = "technical_content_evaluator"), id = "mine")
        val remote = syncEntry(watch, syncResult("other", at = 20, profile = "quick_brief"), id = "theirs")

        val result = merge(listOf(local), listOf(remote))

        val after = apply(listOf(local), result)
        assertEquals(1, after.size)
        assertEquals("mine", after.single().id)
        assertEquals(listOf("other"), after.single().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `a bare copy of a summary is not kept beside the full one`() {
        val full = syncResult("The same text", at = 100, profile = "technical_content_evaluator").copy(provider = "nvidia", model = "m")
        val bare = syncResult("  The same text ", at = 100, language = null).copy(length = SummaryLength.NONE, createdOn = 100)
        val local = syncEntry(short, full, id = "mine")
        val remote = syncEntry(watch, bare, id = "theirs")

        val after = apply(listOf(local), merge(listOf(local), listOf(remote)))

        val results = after.single().allResultsOldestFirst()
        assertEquals(1, results.size)
        assertEquals("nvidia", results.single().provider)
    }

    @Test
    fun `local copies of one video are merged even when no other device is involved`() {
        val one = syncEntry(short, syncResult("first", at = 10, profile = "quick_brief"), id = "one")
        val two = syncEntry(watch, syncResult("second", at = 20, profile = "critical_analyst"), id = "two")

        val result = merge(listOf(one, two))
        val after = apply(listOf(one, two), result)

        assertEquals(1, after.size)
        assertEquals(listOf("second"), after.single().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `an old imported entry and a newer real summary of the same video become one entry with the real one`() {
        val imported = syncEntry("https://www.youtube.com/watch?v=dQw4w9WgXcQ", syncResult("imported text", at = 0), id = "imp")
        val real = syncEntry(
            "https://youtube.com/watch?v=dQw4w9WgXcQ&is=abc123",
            syncResult("real text", at = 500, profile = "default").copy(provider = "nvidia", model = "m"),
            id = "real",
        )

        val after = apply(listOf(imported, real), merge(listOf(imported, real)))

        assertEquals(1, after.size)
        assertEquals(listOf("real text"), after.single().allResultsOldestFirst().map { it.summary })
    }

    @Test
    fun `an old summary is not kept beside a newer one with the same text`() {
        val old = syncEntry("https://www.youtube.com/watch?v=dQw4w9WgXcQ", syncResult("same", at = 0), id = "old")
        val new = syncEntry("https://youtube.com/watch?v=dQw4w9WgXcQ&is=zzz", syncResult("same", at = 900, profile = "default"), id = "new")

        val after = apply(listOf(old, new), merge(listOf(old, new)))

        assertEquals(1, after.size)
        assertEquals(900L, after.single().allResultsOldestFirst().single().createdOn)
    }

    @Test
    fun `a deletion written with the old key still deletes the entry`() {
        val local = syncEntry(short, syncResult("old", at = 10), id = "mine")
        val oldKeyDeletion = HistoryDeletion(entryKey = "link:$short", deletedAt = 50)

        val result = merge(listOf(local), deletions = listOf(oldKeyDeletion))

        assertEquals(listOf("mine"), result.deleteIds)
    }

    @Test
    fun `merging link forms again changes nothing and the order of the devices does not matter`() {
        val local = syncEntry(short, syncResult("mine", at = 10, profile = "quick_brief"), id = "mine")
        val one = syncEntry(watch, syncResult("one", at = 20, profile = "critical_analyst"), id = "one")
        val two = syncEntry(watch, syncResult("two", at = 30, profile = "curious_learner"), id = "two")

        val forward = apply(listOf(local), merge(listOf(local), listOf(one), listOf(two)))
        val backward = apply(listOf(local), merge(listOf(local), listOf(two), listOf(one)))
        val again = apply(forward, merge(forward, listOf(one), listOf(two)))

        assertEquals(canonical(forward), canonical(backward))
        assertEquals(canonical(forward), canonical(again))
        assertEquals(1, forward.size)
    }
}
