package io.github.utubesummary.domain.sync

import io.github.utubesummary.testutil.FakeSyncScheduler
import io.github.utubesummary.testutil.FakeSyncScheduler.Request
import io.github.utubesummary.testutil.FakeUserPreferencesRepository
import io.github.utubesummary.testutil.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncTriggerTest {

    private val preferences = FakeUserPreferencesRepository()
    private val scheduler = FakeSyncScheduler()
    private val clock = TestClock(now = 1_000_000L)
    private val trigger = SyncTrigger(preferences, scheduler, clock)

    private suspend fun turnSyncOn(lastSync: Long = 0L, wifiOnly: Boolean = false) {
        preferences.setSyncSetup(enabled = true, folderUri = "content://tree", deviceId = "d1", deviceName = "Phone")
        preferences.setSyncStatus(time = lastSync, added = 0, removed = 0, error = "")
        preferences.setSyncWifiOnly(wifiOnly)
    }

    // --- while sync is off nothing is scheduled ---

    @Test
    fun `nothing is scheduled while sync is off`() = runTest {
        trigger.onAppForeground()
        trigger.onHistoryChanged()
        trigger.onAppBackground()

        assertTrue(scheduler.requests.isEmpty())
    }

    // --- after a change ---

    @Test
    fun `a change is synced a minute later`() = runTest {
        turnSyncOn()

        trigger.onHistoryChanged()

        assertEquals(Request(SYNC_AFTER_CHANGE_DELAY_MILLIS, wifiOnly = false), scheduler.waiting)
    }

    @Test
    fun `more changes replace the waiting sync instead of adding one`() = runTest {
        turnSyncOn()

        trigger.onHistoryChanged()
        trigger.onHistoryChanged()

        assertEquals(2, scheduler.requests.size)
        assertEquals(Request(SYNC_AFTER_CHANGE_DELAY_MILLIS, wifiOnly = false), scheduler.waiting)
    }

    // --- coming to the foreground ---

    @Test
    fun `coming back right after a sync does not sync again`() = runTest {
        turnSyncOn(lastSync = clock.now - 60_000L)

        trigger.onAppForeground()

        assertTrue(scheduler.requests.isEmpty())
    }

    @Test
    fun `coming back after five minutes syncs at once`() = runTest {
        turnSyncOn(lastSync = clock.now - SYNC_FOREGROUND_MIN_INTERVAL_MILLIS)

        trigger.onAppForeground()

        assertEquals(Request(0L, wifiOnly = false), scheduler.waiting)
    }

    @Test
    fun `a first start without any sync yet syncs at once`() = runTest {
        turnSyncOn(lastSync = 0L)

        trigger.onAppForeground()

        assertEquals(Request(0L, wifiOnly = false), scheduler.waiting)
    }

    // --- leaving the app ---

    @Test
    fun `leaving the app with a change waiting syncs at once`() = runTest {
        turnSyncOn()
        trigger.onHistoryChanged()

        trigger.onAppBackground()

        assertEquals(Request(0L, wifiOnly = false), scheduler.waiting)
    }

    @Test
    fun `leaving the app without a change schedules nothing`() = runTest {
        turnSyncOn()

        trigger.onAppBackground()

        assertTrue(scheduler.requests.isEmpty())
    }

    @Test
    fun `leaving the app twice syncs only once`() = runTest {
        turnSyncOn()
        trigger.onHistoryChanged()
        trigger.onAppBackground()
        val count = scheduler.requests.size

        trigger.onAppBackground()

        assertEquals(count, scheduler.requests.size)
    }

    @Test
    fun `a change that a running sync already includes is not synced again on leaving`() = runTest {
        turnSyncOn()
        trigger.onHistoryChanged()
        val count = scheduler.requests.size

        trigger.onSyncStarting()
        trigger.onAppBackground()

        assertEquals(count, scheduler.requests.size)
    }

    // --- the network rule ---

    @Test
    fun `the wi-fi switch is passed to every scheduled sync`() = runTest {
        turnSyncOn(wifiOnly = true)

        trigger.onHistoryChanged()
        assertEquals(true, scheduler.waiting?.wifiOnly)

        trigger.onAppBackground()
        assertEquals(Request(0L, wifiOnly = true), scheduler.waiting)
    }

    @Test
    fun `changing the wi-fi switch replaces a waiting sync with the new rule`() = runTest {
        turnSyncOn(wifiOnly = false)
        trigger.onHistoryChanged()

        preferences.setSyncWifiOnly(true)
        trigger.onSettingsChanged()

        assertEquals(Request(SYNC_AFTER_CHANGE_DELAY_MILLIS, wifiOnly = true), scheduler.waiting)
    }

    @Test
    fun `changing the wi-fi switch with nothing waiting schedules nothing`() = runTest {
        turnSyncOn()

        preferences.setSyncWifiOnly(true)
        trigger.onSettingsChanged()

        assertTrue(scheduler.requests.isEmpty())
    }

    // --- turning sync off ---

    @Test
    fun `turning sync off drops the waiting sync and forgets the pending change`() = runTest {
        turnSyncOn()
        trigger.onHistoryChanged()

        preferences.setSyncSetup(enabled = false, folderUri = "content://tree", deviceId = "d1", deviceName = "Phone")
        trigger.onSettingsChanged()

        assertNull(scheduler.waiting)
        assertEquals(1, scheduler.cancelCount)

        // Sync on again: leaving the app must not sync a change that was forgotten.
        turnSyncOn()
        val count = scheduler.requests.size
        trigger.onAppBackground()
        assertEquals(count, scheduler.requests.size)
    }
}
