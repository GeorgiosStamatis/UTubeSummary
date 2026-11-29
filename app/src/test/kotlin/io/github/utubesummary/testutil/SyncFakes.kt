package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.DeviceNameProvider
import io.github.utubesummary.domain.provider.IdGenerator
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
