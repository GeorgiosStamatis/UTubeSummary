package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.HISTORY_DELETION_RETENTION_MILLIS
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.SyncDevice
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.historyEntryKey
import io.github.utubesummary.testutil.FakeHistoryQuestionRepository
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The questions travel with the sync: two simulated devices share one folder (see `docs/SAVED_QUESTIONS.md`, section 7). */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncQuestionsTest {

    private val folder = FakeSyncFolder()
    private val clock = TestClock(now = 10 * HISTORY_DELETION_RETENTION_MILLIS)
    private val link = "https://example.com/a"
    private val key = "link:https://example.com/a"

    private inner class Device(val id: String, scope: TestScope) {
        val history = FakeHistoryRepository()
        val questions = FakeHistoryQuestionRepository()
        private val useCase = SyncHistoryUseCase(
            history, FakeUserPreferencesRepository(), folder, clock, UnconfinedTestDispatcher(scope.testScheduler), questions,
        )

        suspend fun sync(): SyncOutcome = useCase(SyncDevice(id, id))

        /** The user deletes the entry: the entry with its remembered deletion, and its questions. */
        suspend fun deleteEntry(entryId: String) {
            history.nowMillis = clock.now
            val entryKey = historyEntryKey(history.items.single { it.id == entryId })!!
            history.deleteSummary(entryId)
            questions.deleteOfEntry(entryKey)
        }
    }

    private fun question(id: String, at: Long, entry: String = key) =
        HistoryQuestion(id = id, entryKey = entry, question = "question $id", answer = "answer $id", askedAt = at)

    private fun TestScope.devices(): Pair<Device, Device> {
        val phone = Device("phone", this)
        val tablet = Device("tablet", this)
        phone.history.items += syncEntry(link, syncResult("summary", at = 10), id = "p1")
        return phone to tablet
    }

    @Test
    fun `a question asked on one device reaches the other and goes back unchanged`() = runTest {
        val (phone, tablet) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))

        phone.sync()
        tablet.sync()
        phone.sync()

        assertEquals(listOf("0000000000000001"), tablet.questions.getAll().map { it.id })
        assertEquals(phone.questions.getAll(), tablet.questions.getAll())
    }

    @Test
    fun `a deleted question disappears on the other device and stays deleted`() = runTest {
        val (phone, tablet) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))
        phone.sync()
        tablet.sync()

        clock.now += 1_000
        phone.questions.now = clock.now
        phone.questions.delete("0000000000000001")
        phone.sync()
        tablet.sync()
        // The phone reads the tablet's file again, which no longer holds it; nothing brings it back.
        phone.sync()

        assertTrue(tablet.questions.getAll().isEmpty())
        assertTrue(phone.questions.getAll().isEmpty())
        assertEquals(listOf("0000000000000001"), tablet.questions.getDeletions().map { it.id })
    }

    @Test
    fun `a stale device does not bring a deleted question back`() = runTest {
        val (phone, tablet) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))
        phone.sync()
        tablet.sync()

        clock.now += 1_000
        phone.questions.now = clock.now
        phone.questions.delete("0000000000000001")
        phone.sync()
        // The tablet's file still holds the question; the phone reads it again.
        phone.sync()
        tablet.sync()

        assertTrue(phone.questions.getAll().isEmpty())
        assertTrue(tablet.questions.getAll().isEmpty())
    }

    @Test
    fun `deleting an entry removes its questions on the other device, a later question stays`() = runTest {
        val (phone, tablet) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))
        phone.sync()
        tablet.sync()

        clock.now += 1_000
        phone.deleteEntry("p1")
        phone.sync()
        // Another question is asked on the tablet after the deletion (the entry is deleted there at the next sync).
        clock.now += 1_000
        tablet.questions.add(question("0000000000000002", at = clock.now))
        tablet.sync()

        assertTrue(tablet.history.items.isEmpty())
        assertEquals(listOf("0000000000000002"), tablet.questions.getAll().map { it.id })
        // Only the question asked after the deletion survives anywhere; the one asked before is gone from the phone's file too.
        phone.sync()
        assertEquals(listOf("0000000000000002"), phone.questions.getAll().map { it.id })
    }

    @Test
    fun `a question of an entry that has not arrived is kept, written and shown when the entry arrives`() = runTest {
        val phone = Device("phone", this)
        val tablet = Device("tablet", this)
        // The tablet has a question about a page that only the phone will have later.
        tablet.questions.add(question("0000000000000001", at = clock.now))
        tablet.sync()
        phone.sync()

        assertEquals(listOf("0000000000000001"), phone.questions.getAll().map { it.id })
        assertTrue(phone.history.items.isEmpty())

        tablet.history.items += syncEntry(link, syncResult("summary", at = 10), id = "t1")
        tablet.sync()
        phone.sync()

        assertEquals(1, phone.history.items.size)
        assertEquals(listOf("0000000000000001"), phone.questions.getAll().map { it.id })
    }

    @Test
    fun `a question whose entry never arrived is dropped after a year`() = runTest {
        val phone = Device("phone", this)
        phone.questions.add(question("0000000000000001", at = clock.now))
        phone.sync()

        clock.now += HISTORY_DELETION_RETENTION_MILLIS + 1_000
        phone.sync()

        assertTrue(phone.questions.getAll().isEmpty())
    }

    @Test
    fun `the own file is written again only when a question changed`() = runTest {
        val (phone, _) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))

        phone.sync()
        clock.now += 5_000
        phone.sync()
        assertEquals(1, folder.writes.size)

        phone.questions.add(question("0000000000000002", at = clock.now))
        phone.sync()
        assertEquals(2, folder.writes.size)
    }

    @Test
    fun `the file of an older device without questions does not remove a question`() = runTest {
        val (phone, tablet) = devices()
        phone.questions.add(question("0000000000000001", at = clock.now))
        phone.sync()
        // The tablet is an older app: its file has no question lines.
        tablet.history.items += syncEntry(link, syncResult("summary", at = 10), id = "t1")
        val old = SyncHistoryUseCase(
            tablet.history, FakeUserPreferencesRepository(), folder, clock, UnconfinedTestDispatcher(testScheduler),
        )
        old(SyncDevice("tablet", "tablet"))
        phone.sync()

        assertEquals(listOf("0000000000000001"), phone.questions.getAll().map { it.id })
    }
}
