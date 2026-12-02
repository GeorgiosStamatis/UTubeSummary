package io.github.utubesummary.domain.provider

/** Looks after the History database file: its size and getting rid of free pages that deletions leave behind. */
interface DatabaseMaintenance {
    /** The bytes the database takes on the device (the file and its write-ahead log). */
    suspend fun sizeBytes(): Long

    /**
     * Rewrites the database file when enough of it is free (see `isCompactionWorthIt`) and the device has the
     * room for it. Returns true when the file was compacted. It never throws for a database that is busy or full;
     * it is tried again at the next start.
     */
    suspend fun compactIfWorthIt(): Boolean
}

/** The downloaded thumbnails and icons that are kept on the device. */
interface ImageCacheStorage {
    suspend fun sizeBytes(): Long

    suspend fun clear()
}
