package io.github.utubesummary.domain.usecase

import io.github.utubesummary.model.SyncDeviceProblem
import io.github.utubesummary.model.HistoryQuestion
import io.github.utubesummary.model.SyncOutcome
import io.github.utubesummary.model.syncFileName
import io.github.utubesummary.testutil.FakeHistoryQuestionRepository
import io.github.utubesummary.testutil.FakeHistoryRepository
import io.github.utubesummary.testutil.FakeSyncFolder
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import io.github.utubesummary.testutil.canonical
import io.github.utubesummary.testutil.syncEntry
import io.github.utubesummary.testutil.syncResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncDeviceUseCasesTest {

    private val folder = FakeSyncFolder()
    private val clock = TestClock(now = 1_000L)

    private inner class Device(scope: TestScope, val id: String) {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        val history = FakeHistoryRepository()
        val questions = FakeHistoryQuestionRepository()
        val preferences = FakeUserPreferencesRepository()
        val syncNow = SyncNowUseCase(
            preferences,
            SyncHistoryUseCase(history, preferences, folder, clock, dispatcher, questions),
            SnapshotHistoryUseCase(history, folder, clock, dispatcher, questions),
            BackupHistoryUseCase(history, FakeSyncFolder(), preferences, clock, dispatcher),
            clock,
        )
        val list = ListSyncDevicesUseCase(folder, preferences, dispatcher)
        val forget = ForgetSyncDeviceUseCase(history, folder, preferences, syncNow, dispatcher, questions)

        suspend fun turnSyncOn() {
            preferences.setSyncSetup(enabled = true, folderUri = "content://tree", deviceId = id, deviceName = "Device $id")
        }

        fun links() = history.items.mapNotNull { it.sourceLink }.toSet()

        fun at(time: Long) {
            clock.now = time
            history.nowMillis = time
        }
    }

    private suspend fun TestScope.device(id: String) = Device(this, id).also { it.turnSyncOn() }

    // --- listing ---

    @Test
    fun `the list shows the other devices with their name, time and number of entries`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.history.items += syncEntry("https://a", syncResult("a", at = 10), id = "ta")
        tablet.at(2_000)
        tablet.syncNow()
        phone.at(3_000)
        phone.syncNow()

        val listed = phone.list() as SyncDevicesResult.Loaded

        val device = listed.devices.single()
        assertEquals(syncFileName("tablet"), device.fileName)
        assertEquals("Device tablet", device.deviceName)
        assertEquals(1, device.entryCount)
        assertEquals(2_000L, device.writtenAt)
        assertNull(device.problem)
    }

    @Test
    fun `a copy of a device file is not listed as a device`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.history.items += syncEntry("https://a", syncResult("a", at = 10), id = "ta")
        tablet.at(2_000)
        tablet.syncNow()
        folder.plant("history-tablet (1).json", folder.files.getValue(syncFileName("tablet")))
        folder.plant(syncFileName("other"), folder.files.getValue(syncFileName("tablet")))

        val listed = phone.list() as SyncDevicesResult.Loaded

        // "other" holds the header of the tablet: the name and the header disagree, so it is a copy too.
        assertEquals(listOf(syncFileName("tablet")), listed.devices.map { it.fileName })
    }

    @Test
    fun `an unreadable file and a file of a newer version are listed with their problem`() = runTest {
        val phone = device("phone")
        folder.plant("history-broken.json", "not json")
        folder.plant("history-future.json", """{"app":"utubesummary","format":99,"deviceName":"Future"}""")

        val devices = (phone.list() as SyncDevicesResult.Loaded).devices.associateBy { it.fileName }

        assertEquals(SyncDeviceProblem.Unreadable, devices.getValue("history-broken.json").problem)
        assertEquals(SyncDeviceProblem.NewerVersion, devices.getValue("history-future.json").problem)
        assertEquals("Future", devices.getValue("history-future.json").deviceName)
    }

    @Test
    fun `an unreachable folder fails the list`() = runTest {
        val phone = device("phone")
        folder.unreachable = true

        assertTrue(phone.list() is SyncDevicesResult.Failed)
    }

    // --- forgetting ---

    @Test
    fun `forgetting a device deletes its file and keeps its entries`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.history.items += syncEntry("https://a", syncResult("a", at = 10), id = "ta")
        tablet.at(2_000)
        tablet.syncNow()
        phone.at(3_000)

        val result = phone.forget(syncFileName("tablet"))

        assertTrue(result is ForgetDeviceResult.Forgotten)
        assertEquals(SyncOutcome.Synced(added = 0, removed = 0), (result as ForgetDeviceResult.Forgotten).syncOutcome)
        assertFalse(syncFileName("tablet") in folder.files)
        assertEquals(setOf("https://a"), phone.links())
        assertTrue(syncFileName("phone") in folder.files)
    }

    @Test
    fun `what the forgotten device had deleted still reaches the other devices`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        val laptop = device("laptop")
        phone.history.items += syncEntry("https://x", syncResult("x", at = 10), id = "px")
        phone.at(1_000)
        phone.syncNow()
        tablet.syncNow()
        laptop.syncNow()

        // The tablet deletes X and syncs; the laptop has not synced since.
        tablet.at(2_000)
        tablet.history.deleteSummary(tablet.history.items.single().id)
        tablet.syncNow()
        phone.at(3_000)
        phone.forget(syncFileName("tablet"))
        assertEquals(emptySet<String>(), phone.links())

        // The laptop syncs after the tablet's file is gone: the deletion arrives through the phone's file.
        laptop.at(4_000)
        laptop.syncNow()

        assertEquals(emptySet<String>(), laptop.links())
        assertEquals(canonical(phone.history.items), canonical(laptop.history.items))
    }

    @Test
    fun `the questions the forgotten device had deleted are deleted on the other devices too`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        val laptop = device("laptop")
        phone.history.items += syncEntry("https://x", syncResult("x", at = 10), id = "px")
        phone.questions.add(HistoryQuestion("0000000000000001", "link:https://x", "q", "a", askedAt = 500))
        phone.at(1_000)
        phone.syncNow()
        tablet.syncNow()
        laptop.syncNow()
        assertEquals(1, laptop.questions.getAll().size)

        // The tablet deletes the question and syncs; the laptop has not synced since.
        tablet.at(2_000)
        tablet.questions.now = 2_000
        tablet.questions.delete("0000000000000001")
        tablet.syncNow()
        phone.at(3_000)
        phone.forget(syncFileName("tablet"))
        assertEquals(emptyList<HistoryQuestion>(), phone.questions.getAll())

        laptop.at(4_000)
        laptop.syncNow()

        assertEquals(emptyList<HistoryQuestion>(), laptop.questions.getAll())
    }

    @Test
    fun `a device that is still in use comes back at its next sync`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.history.items += syncEntry("https://a", syncResult("a", at = 10), id = "ta")
        tablet.at(2_000)
        tablet.syncNow()
        phone.at(3_000)
        phone.forget(syncFileName("tablet"))

        tablet.at(4_000)
        tablet.syncNow()

        assertTrue(syncFileName("tablet") in folder.files)
        assertEquals(1, (phone.list() as SyncDevicesResult.Loaded).devices.size)
    }

    @Test
    fun `this device's own file cannot be forgotten`() = runTest {
        val phone = device("phone")
        phone.syncNow()

        val result = phone.forget(syncFileName("phone"))

        assertEquals(ForgetDeviceResult.OwnDevice, result)
        assertTrue(syncFileName("phone") in folder.files)
    }

    @Test
    fun `forgetting needs sync to be on`() = runTest {
        val phone = Device(this, "phone")

        assertEquals(ForgetDeviceResult.NotEnabled, phone.forget("history-tablet.json"))
    }

    @Test
    fun `when the sync before it fails nothing is deleted`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.history.items += syncEntry("https://a", syncResult("a", at = 10), id = "ta")
        tablet.at(2_000)
        tablet.syncNow()
        folder.unreachable = true

        val result = phone.forget(syncFileName("tablet"))
        folder.unreachable = false

        assertTrue(result is ForgetDeviceResult.Failed)
        assertTrue(syncFileName("tablet") in folder.files)
    }

    @Test
    fun `forgetting while a sync runs waits and deletes nothing`() = runTest {
        val phone = device("phone")
        val tablet = device("tablet")
        tablet.syncNow()
        val release = CompletableDeferred<Unit>()
        folder.onList = { release.await() }
        val running = launch(UnconfinedTestDispatcher(testScheduler)) { phone.syncNow() }
        runCurrent()

        val result = phone.forget(syncFileName("tablet"))
        release.complete(Unit)
        running.join()

        assertEquals(ForgetDeviceResult.Busy, result)
        assertTrue(syncFileName("tablet") in folder.files)
    }
}
