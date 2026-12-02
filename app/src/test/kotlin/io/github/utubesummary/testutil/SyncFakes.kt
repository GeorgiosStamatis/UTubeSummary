package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.DeviceNameProvider
import io.github.utubesummary.domain.provider.HistoryChangeListener
import io.github.utubesummary.domain.provider.IdGenerator
import io.github.utubesummary.domain.provider.SyncScheduler
import io.github.utubesummary.domain.provider.SyncFolderAccess

/** Folder access held in memory: remembers which folders were granted and what they are called. */
class FakeSyncFolderAccess : SyncFolderAccess {
    val granted = mutableListOf<String>()
    val names = mutableMapOf<String, String>()

    /** Makes [grantAccess] fail like a picker result that cannot be kept. */
    var failGrant = false

    override fun grantAccess(folderUri: String) {
        if (failGrant) throw SecurityException("Permission cannot be kept")
        granted += folderUri
    }

    /** Folders whose permission Android has taken away. */
    val lost = mutableSetOf<String>()

    override fun hasAccess(folderUri: String): Boolean = folderUri !in lost

    override fun folderName(folderUri: String): String? = names[folderUri]
}

class FakeDeviceNameProvider(private val name: String = "Pixel") : DeviceNameProvider {
    override fun defaultName(): String = name
}

/** Ids like "1bcdef01-2345-6789-abcd": the set-up removes the dashes and keeps the first 12 characters. */
class CountingIdGenerator : IdGenerator {
    private var counter = 0
    override fun newId(): String = "${++counter}bcdef01-2345-6789-abcd"
}

/** A scheduler that only remembers what it was asked: the waiting sync, or none. */
class FakeSyncScheduler : SyncScheduler {
    data class Request(val delayMillis: Long, val wifiOnly: Boolean)

    /** What is waiting now; null after [cancel] or before anything was scheduled. */
    var waiting: Request? = null
        private set
    val requests = mutableListOf<Request>()
    var cancelCount = 0
        private set

    override fun schedule(delayMillis: Long, wifiOnly: Boolean) {
        Request(delayMillis, wifiOnly).also {
            requests += it
            waiting = it
        }
    }

    override fun cancel() {
        cancelCount++
        waiting = null
    }
}

/** Counts how often the History was changed by the user. */
class CountingHistoryChangeListener : HistoryChangeListener {
    var count = 0
        private set

    override suspend fun onHistoryChanged() {
        count++
    }
}
