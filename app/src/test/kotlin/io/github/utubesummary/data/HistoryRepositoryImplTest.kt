package io.github.utubesummary.data

import androidx.paging.PagingSource
import io.github.utubesummary.data.local.database.entity.HistoryDeletionEntity
import io.github.utubesummary.data.local.database.entity.HistoryEntity
import io.github.utubesummary.data.repository.HistoryRepositoryImpl
import io.github.utubesummary.data.repository.escapeLikePattern
import io.github.utubesummary.data.local.database.mapper.toEntity
import io.github.utubesummary.model.HistoryDeletion
import io.github.utubesummary.model.HistoryLengthResult
import io.github.utubesummary.model.HistorySummary
import io.github.utubesummary.model.SummaryLength
import io.github.utubesummary.model.SummaryType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import io.github.utubesummary.domain.provider.Clock
import io.github.utubesummary.testutil.CountingHistoryChangeListener

class HistoryRepositoryImplTest {

    /** In-memory DAO whose reads yield, so unsynchronized read-modify-write cycles interleave. */
    private class FakeHistoryDao : HistoryDao {
        val rows = linkedMapOf<String, HistoryEntity>()

        override fun getSummaries(
            query: String,
            type: SummaryType?,
            profileKey: String?,
            pinnedOnly: Boolean,
            sort: Int,
        ): PagingSource<Int, HistoryEntity> = error("not used")

        override suspend fun setPinned(id: String, pinned: Boolean, pinnedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(pinned = pinned, pinnedAt = pinnedAt) }
        }

        override suspend fun insert(summary: HistoryEntity) {
            rows[summary.id] = summary
        }

        override suspend fun insertAll(summaries: List<HistoryEntity>) {
            summaries.forEach { rows.putIfAbsent(it.id, it) }
        }

        override suspend fun getByIds(ids: List<String>): List<HistoryEntity> = rows.values.filter { it.id in ids }

        override suspend fun getAllSourceLinks(): List<String> = rows.values.mapNotNull { it.sourceLink }

        override suspend fun getAllBySourceLink(link: String): List<HistoryEntity> {
            yield()
            return rows.values.filter { it.sourceLink == link }.sortedByDescending { it.createdOn }
        }

        override suspend fun getAllLinks(): List<HistoryLinkRow> =
            rows.values.mapNotNull { row -> row.sourceLink?.let { HistoryLinkRow(row.id, it) } }

        override suspend fun getAllBySourceText(text: String): List<HistoryEntity> =
            rows.values.filter { it.sourceText == text }

        override suspend fun getAll(): List<HistoryEntity> = rows.values.toList()

        override suspend fun getPageAfter(afterId: String, limit: Int): List<HistoryEntity> =
            rows.values.filter { it.id > afterId }.sortedBy { it.id }.take(limit)

        override suspend fun deleteById(id: String) {
            rows.remove(id)
        }

        override suspend fun deleteByIds(ids: List<String>) {
            ids.forEach { rows.remove(it) }
        }

        val deletions = linkedMapOf<Pair<String, String>, HistoryDeletionEntity>()

        override suspend fun insertDeletion(deletion: HistoryDeletionEntity) {
            deletions[deletion.entryKey to deletion.variantKey] = deletion
        }

        override suspend fun getDeletions(): List<HistoryDeletionEntity> = deletions.values.toList()

        override suspend fun deleteDeletions(entryKey: String, variantKeys: List<String>) {
            variantKeys.forEach { deletions.remove(entryKey to it) }
        }

        override suspend fun pruneDeletions(cutoff: Long) {
            deletions.values.removeAll { it.deletedAt < cutoff }
        }
    }

    private fun summary(
        length: SummaryLength,
        text: String,
        profileId: String? = null,
        link: String = "https://example.com/video",
    ) = HistorySummary(
        title = "Title",
        length = length,
        type = SummaryType.ARTICLE,
        sourceLink = link,
        lengthResults = mapOf(
            length to HistoryLengthResult(length = length, summary = text, profileId = profileId)
        ),
    )

    @Test
    fun `a merged entry is stamped with the time of the clock`() = runTest {
        val dao = FakeHistoryDao()
        var now = 1_000L
        val repository = HistoryRepositoryImpl(dao, clock = object : Clock {
            override fun nowMillis(): Long = now
        })

        repository.addSummary(summary(SummaryLength.SHORT, "short"))
        now = 2_000L
        repository.addSummary(summary(SummaryLength.LONG, "long"))

        assertEquals(2_000L, dao.rows.values.single().createdOn)
    }

    @Test
    fun `a new summary of the same link replaces the earlier one whatever its length`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.SHORT, "short"))
        repository.addSummary(summary(SummaryLength.LONG, "long"))

        assertEquals(1, dao.rows.size)
        val row = dao.rows.values.single()
        assertEquals(setOf(SummaryLength.LONG), row.lengthResults!!.keys)
        assertTrue(row.alternatives.isNullOrEmpty())
    }

    @Test
    fun `a result of another profile replaces the old one`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.MEDIUM, "default result"))
        repository.addSummary(summary(SummaryLength.MEDIUM, "brief result", profileId = "quick_brief"))

        val row = dao.rows.values.single()
        val current = row.lengthResults!!.getValue(SummaryLength.MEDIUM)
        assertEquals("brief result", current.summary)
        assertEquals("quick_brief", current.profileId)
        assertTrue(row.alternatives.isNullOrEmpty())
        assertEquals(" quick_brief ", row.variantKeys)
    }

    @Test
    fun `the same profile and language replaces its result instead of adding a duplicate`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.MEDIUM, "first", profileId = "quick_brief"))
        repository.addSummary(summary(SummaryLength.MEDIUM, "second", profileId = "quick_brief"))

        val row = dao.rows.values.single()
        assertEquals("second", row.lengthResults!!.getValue(SummaryLength.MEDIUM).summary)
        assertTrue(row.alternatives.isNullOrEmpty())
    }

    @Test
    fun `a new summary under another form of the YouTube link replaces the old entry`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.NONE, "imported", link = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        repository.addSummary(summary(SummaryLength.MEDIUM, "real", link = "https://youtu.be/dQw4w9WgXcQ?si=xyz"))

        assertEquals(1, dao.rows.size)
        val row = dao.rows.values.single()
        assertEquals(listOf("real"), row.lengthResults!!.values.map { it.summary })
    }

    @Test
    fun `a new summary of a web page under another form of its link replaces the old entry`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.MEDIUM, "first", link = "https://www.example.com/post/"))
        repository.addSummary(summary(SummaryLength.MEDIUM, "second", link = "http://example.com/post?utm_source=x#top"))

        assertEquals(1, dao.rows.size)
        assertEquals("second", dao.rows.values.single().lengthResults!!.getValue(SummaryLength.MEDIUM).summary)
    }

    @Test
    fun `two different pages stay two entries`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        repository.addSummary(summary(SummaryLength.MEDIUM, "one", link = "https://example.com/one"))
        repository.addSummary(summary(SummaryLength.MEDIUM, "two", link = "https://example.com/two?page=2"))

        assertEquals(2, dao.rows.size)
    }

    @Test
    fun `entries of one video that were already doubled are joined when a new summary is saved`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)
        val first = summary(SummaryLength.MEDIUM, "one", link = "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        val second = summary(SummaryLength.MEDIUM, "two", link = "https://youtube.com/watch?v=dQw4w9WgXcQ&is=abc")
        repository.addSummaries(listOf(first, second))
        assertEquals(2, dao.rows.size)

        repository.addSummary(summary(SummaryLength.MEDIUM, "three", link = "https://youtu.be/dQw4w9WgXcQ"))

        assertEquals(1, dao.rows.size)
        assertEquals("three", dao.rows.values.single().lengthResults!!.getValue(SummaryLength.MEDIUM).summary)
    }

    @Test
    fun `overlapping saves of the same link leave one entry with one of the summaries`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)

        listOf(
            async { repository.addSummary(summary(SummaryLength.SHORT, "short")) },
            async { repository.addSummary(summary(SummaryLength.LONG, "long")) },
        ).awaitAll()

        assertEquals(1, dao.rows.size)
        assertEquals(1, dao.rows.values.single().lengthResults!!.size)
    }

    @Test
    fun `the pages of the History cover every entry once, in the order of their ids`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)
        repository.addSummaries((1..7).map { summary(SummaryLength.SHORT, "text $it", link = "https://example.com/$it").copy(id = "id-$it") })

        val pages = mutableListOf<List<String>>()
        repository.forEachSummaryPage(3) { page -> pages += page.map { it.id } }

        assertEquals(listOf(listOf("id-1", "id-2", "id-3"), listOf("id-4", "id-5", "id-6"), listOf("id-7")), pages)
    }

    @Test
    fun `an empty History has no pages and a page that is exactly full ends without a spare call`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)
        var calls = 0
        repository.forEachSummaryPage(3) { calls++ }
        assertEquals(0, calls)

        repository.addSummaries((1..3).map { summary(SummaryLength.SHORT, "text $it", link = "https://example.com/$it").copy(id = "id-$it") })
        repository.forEachSummaryPage(3) { calls++ }
        assertEquals(1, calls)
    }

    @Test
    fun `addSummaries restores an entry exactly as it was`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)
        val deleted = summary(SummaryLength.SHORT, "short").copy(createdOn = 1_000L)

        repository.addSummaries(listOf(deleted))

        val restored = dao.rows.getValue(deleted.id)
        assertEquals(1_000L, restored.createdOn)
        assertTrue(restored.lengthResults!!.containsKey(SummaryLength.SHORT))
    }

    @Test
    fun `search wildcards are escaped so they match literally`() {
        assertEquals("100\\% sure", escapeLikePattern("100% sure"))
        assertEquals("snake\\_case", escapeLikePattern("snake_case"))
        assertEquals("a\\\\b", escapeLikePattern("a\\b"))
        assertEquals("plain", escapeLikePattern("plain"))
    }

    @Test
    fun `pinning survives a new summary of the same item`() = runTest {
        val dao = FakeHistoryDao()
        val repository = HistoryRepositoryImpl(dao)
        repository.addSummary(summary(SummaryLength.SHORT, "short"))
        val id = dao.rows.keys.single()

        repository.setPinned(id, true)
        repository.addSummary(summary(SummaryLength.LONG, "long"))

        assertTrue(dao.rows.values.single().pinned)
        assertEquals(1, dao.rows.values.single().lengthResults!!.size)
    }

    // --- remembered deletions, for syncing History between devices ---

    private fun repositoryAt(dao: FakeHistoryDao, now: () -> Long) =
        HistoryRepositoryImpl(dao, clock = object : Clock {
            override fun nowMillis(): Long = now()
        })

    @Test
    fun `deleting an entry remembers the deletion with the time of the clock`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 5_000L }
        repository.addSummary(summary(SummaryLength.SHORT, "short", link = "https://example.com/a"))
        val id = dao.rows.keys.single()

        repository.deleteSummary(id)

        assertTrue(dao.rows.isEmpty())
        assertEquals(
            listOf(HistoryDeletion("link:https://example.com/a", "", 5_000L)),
            repository.getDeletions(),
        )
    }

    @Test
    fun `deleting an entry without a link or text remembers nothing`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 5_000L }
        dao.rows["x"] = summary(SummaryLength.SHORT, "short").copy(id = "x", sourceLink = null).toEntity()

        repository.deleteSummary("x")

        assertTrue(dao.rows.isEmpty())
        assertTrue(repository.getDeletions().isEmpty())
    }

    @Test
    fun `removing one summary remembers that summary only`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 7_000L }
        val entry = summary(SummaryLength.SHORT, "short", profileId = "quick_brief")

        repository.recordResultRemoval(entry, entry.lengthResults.getValue(SummaryLength.SHORT))

        assertEquals(
            listOf(HistoryDeletion("link:https://example.com/video", "quick_brief||SHORT", 7_000L)),
            repository.getDeletions(),
        )
    }

    @Test
    fun `saving an entry again forgets the deletions of what it holds`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 5_000L }
        val entry = summary(SummaryLength.SHORT, "short", profileId = "quick_brief")
        repository.addSummary(entry)
        repository.deleteSummary(dao.rows.keys.single())
        repository.recordResultRemoval(entry, entry.lengthResults.getValue(SummaryLength.SHORT))
        repository.recordResultRemoval(entry, HistoryLengthResult(SummaryLength.LONG, "x", profileId = "other"))

        repository.addSummaries(listOf(entry))

        // The entry and the summary it holds are forgotten; the removal of another summary stays.
        assertEquals(listOf("other||LONG"), repository.getDeletions().map { it.variantKey })
    }

    @Test
    fun `replacing an entry forgets its deletions too`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 5_000L }
        val entry = summary(SummaryLength.MEDIUM, "text")
        repository.recordResultRemoval(entry, entry.lengthResults.getValue(SummaryLength.MEDIUM))

        repository.replaceSummary(entry)

        assertTrue(repository.getDeletions().isEmpty())
    }

    @Test
    fun `pinning stamps the time of the change`() = runTest {
        val dao = FakeHistoryDao()
        var now = 1_000L
        val repository = repositoryAt(dao) { now }
        repository.addSummary(summary(SummaryLength.SHORT, "short"))
        val id = dao.rows.keys.single()

        now = 2_000L
        repository.setPinned(id, true)
        assertEquals(2_000L, dao.rows.getValue(id).pinnedAt)

        now = 3_000L
        repository.setPinned(id, false)
        assertEquals(3_000L, dao.rows.getValue(id).pinnedAt)
        assertFalse(dao.rows.getValue(id).pinned)
    }

    @Test
    fun `a sync result is written without remembering deletions`() = runTest {
        val dao = FakeHistoryDao()
        val repository = repositoryAt(dao) { 5_000L }
        repository.addSummary(summary(SummaryLength.SHORT, "mine", link = "https://example.com/mine"))
        val mineId = dao.rows.keys.single()
        val incoming = summary(SummaryLength.SHORT, "theirs", link = "https://example.com/theirs")

        repository.applySyncResult(upserts = listOf(incoming), deleteIds = listOf(mineId))

        assertEquals(listOf(incoming.id), dao.rows.keys.toList())
        assertTrue(repository.getDeletions().isEmpty())
    }

    @Test
    fun `old deletions can be pruned`() = runTest {
        val dao = FakeHistoryDao()
        var now = 1_000L
        val repository = repositoryAt(dao) { now }
        val entry = summary(SummaryLength.SHORT, "short")
        repository.recordResultRemoval(entry, entry.lengthResults.getValue(SummaryLength.SHORT))
        now = 9_000L
        repository.recordResultRemoval(entry, HistoryLengthResult(SummaryLength.LONG, "x"))

        repository.pruneDeletions(olderThan = 5_000L)

        assertEquals(listOf(9_000L), repository.getDeletions().map { it.deletedAt })
    }

    // --- telling the sync about changes ---

    @Test
    fun `every change the user makes tells the sync, a sync result does not`() = runTest {
        val dao = FakeHistoryDao()
        val changes = CountingHistoryChangeListener()
        val repository = HistoryRepositoryImpl(dao, changes = changes)
        val entry = summary(SummaryLength.SHORT, "short", link = "https://example.com/a")

        repository.addSummary(entry)
        val id = dao.rows.keys.single()
        assertEquals(1, changes.count)

        repository.setPinned(id, true)
        assertEquals(2, changes.count)

        repository.replaceSummary(entry.copy(id = id))
        assertEquals(3, changes.count)

        repository.addSummaries(listOf(summary(SummaryLength.SHORT, "other", link = "https://example.com/b")))
        assertEquals(4, changes.count)

        repository.recordResultRemoval(entry, entry.lengthResults.getValue(SummaryLength.SHORT))
        assertEquals(5, changes.count)

        repository.deleteSummary(id)
        assertEquals(6, changes.count)

        val fromAnotherDevice = summary(SummaryLength.LONG, "x", link = "https://example.com/c")
        repository.applySyncResult(upserts = listOf(fromAnotherDevice), deleteIds = emptyList())
        assertEquals(6, changes.count)
    }

    @Test
    fun `a restore writes the entries and the deletions and removes the old entries`() = runTest {
        val dao = FakeHistoryDao()
        val changes = CountingHistoryChangeListener()
        val repository = HistoryRepositoryImpl(dao, changes = changes)
        repository.addSummary(summary(SummaryLength.SHORT, "old", link = "https://example.com/old"))
        val oldId = dao.rows.keys.single()
        val restored = summary(SummaryLength.SHORT, "restored", link = "https://example.com/back")
        val deletion = HistoryDeletion("link:https://example.com/old", "", 9_000L)

        repository.restoreHistory(listOf(restored), listOf(oldId), listOf(deletion))

        assertEquals(listOf(restored.id), dao.rows.keys.toList())
        assertEquals(listOf(deletion), repository.getDeletions())
        assertEquals(2, changes.count)
    }
}
