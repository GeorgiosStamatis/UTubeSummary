package io.github.utubesummary.model

/** What the app keeps on the device: the History database, the saved texts and the downloaded images. */
data class StorageUsage(
    val databaseBytes: Long = 0L,
    val savedTexts: SavedTextsUsage = SavedTextsUsage(),
    val imageCacheBytes: Long = 0L,
)
