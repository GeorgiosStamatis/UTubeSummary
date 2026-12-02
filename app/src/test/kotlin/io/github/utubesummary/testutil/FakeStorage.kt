package io.github.utubesummary.testutil

import io.github.utubesummary.domain.provider.DatabaseMaintenance
import io.github.utubesummary.domain.provider.ImageCacheStorage
import java.io.IOException

/** A database whose size and compaction the test decides. */
class FakeDatabaseMaintenance : DatabaseMaintenance {
    var size = 0L
    var compactions = 0
    var fail = false

    override suspend fun sizeBytes(): Long {
        if (fail) throw IOException("The database cannot be read.")
        return size
    }

    override suspend fun compactIfWorthIt(): Boolean {
        if (fail) throw IOException("The database is busy.")
        compactions++
        return true
    }
}

/** An image cache held as a number. */
class FakeImageCacheStorage(var size: Long = 0L) : ImageCacheStorage {
    override suspend fun sizeBytes(): Long = size

    override suspend fun clear() {
        size = 0L
    }
}
