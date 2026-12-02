package io.github.utubesummary

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.domain.usecase.CollapseHistoryUseCase
import io.github.utubesummary.domain.usecase.SweepSavedTextsUseCase
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val IMAGE_CACHE_MAX_BYTES = 50L * 1024 * 1024
private const val IMAGE_MEMORY_PERCENT = 0.15

@HiltAndroidApp
class App : Application(), ImageLoaderFactory {

    @Inject
    lateinit var syncTrigger: SyncTrigger

    @Inject
    lateinit var sweepSavedTexts: SweepSavedTextsUseCase

    @Inject
    lateinit var collapseHistory: CollapseHistoryUseCase

    override fun onCreate() {
        super.onCreate()
        // History sync: sync when the app comes to the foreground, and when it is left with a change pending.
        val process = ProcessLifecycleOwner.get()
        // Saved texts of entries that were removed in the meantime (by a sync, a restore or an import).
        // The History is joined (one entry per video, newest summary) once, before the sweep looks at its links.
        process.lifecycleScope.launch {
            collapseHistory()
            sweepSavedTexts()
        }
        process.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                process.lifecycleScope.launch { syncTrigger.onAppForeground() }
            }

            override fun onStop(owner: LifecycleOwner) {
                process.lifecycleScope.launch { syncTrigger.onAppBackground() }
            }
        })
    }

    /** Shared by thumbnails and favicons: small, capped caches that never grow unbounded. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this).maxSizePercent(IMAGE_MEMORY_PERCENT).build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(IMAGE_CACHE_MAX_BYTES)
                .build()
        }
        // Thumbnails never change: keep them until evicted instead of revalidating.
        .respectCacheHeaders(false)
        .build()
}
