package io.github.utubesummary.data.provider

import android.content.Context
import coil.imageLoader
import io.github.utubesummary.domain.provider.ImageCacheStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The disk cache of the app's image loader (thumbnails and icons). */
class CoilImageCacheStorage(private val context: Context) : ImageCacheStorage {

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { context.imageLoader.diskCache?.size ?: 0L }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            context.imageLoader.diskCache?.clear()
            context.imageLoader.memoryCache?.clear()
        }
    }
}
