package io.github.utubesummary.domain.usecase

import io.github.utubesummary.domain.provider.DatabaseMaintenance
import io.github.utubesummary.domain.provider.ImageCacheStorage
import io.github.utubesummary.domain.provider.IoDispatcher
import io.github.utubesummary.model.StorageUsage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** How much the database, the saved texts and the image cache take. A part that cannot be read counts as nothing. */
class GetStorageUsageUseCase @Inject constructor(
    private val databaseMaintenance: DatabaseMaintenance,
    private val getSavedTextsUsage: GetSavedTextsUsageUseCase,
    private val imageCache: ImageCacheStorage,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): StorageUsage = withContext(ioDispatcher) {
        StorageUsage(
            databaseBytes = orZero { databaseMaintenance.sizeBytes() },
            savedTexts = getSavedTextsUsage(),
            imageCacheBytes = orZero { imageCache.sizeBytes() },
        )
    }

    private suspend fun orZero(read: suspend () -> Long): Long = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        0L
    }
}

/** Deletes the downloaded thumbnails and icons; they are downloaded again when they are shown. */
class ClearImageCacheUseCase @Inject constructor(
    private val imageCache: ImageCacheStorage,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke() = withContext(ioDispatcher) {
        try {
            imageCache.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing to clear that can be reached.
        }
    }
}
