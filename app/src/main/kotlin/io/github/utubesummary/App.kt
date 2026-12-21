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
import io.github.utubesummary.data.provider.FolderLogWriter
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.domain.usecase.CollapseHistoryUseCase
import io.github.utubesummary.domain.usecase.MaintainStorageUseCase
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private const val IMAGE_CACHE_MAX_BYTES = 150L * 1024 * 1024
private const val IMAGE_MEMORY_PERCENT = 0.15

@HiltAndroidApp
class App : Application(), ImageLoaderFactory {

    @Inject
    lateinit var syncTrigger: SyncTrigger

    @Inject
    lateinit var maintainStorage: MaintainStorageUseCase

    /** The log files (Settings → Data → Logs): receives what [AppLog] writes while they are on. */
    @Inject
    lateinit var logWriter: FolderLogWriter

    @Inject
    lateinit var collapseHistory: CollapseHistoryUseCase

    override fun onCreate() {
        super.onCreate()
        AppLog.sink = logWriter
        // The model debug log of 0.9.2 is gone: its requests are logged at the Debug level now.
        runCatching { File(noBackupFilesDir, "llm_debug.log").delete() }
        // History sync: sync when the app comes to the foreground, and when it is left with a change pending.
        val process = ProcessLifecycleOwner.get()
        // The History is joined (one entry per video, newest summary) once; then the storage is tidied:
        // old deletions, saved texts of removed entries, free pages of the database.
        process.lifecycleScope.launch {
            collapseHistory()
            maintainStorage()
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

    /** Shared by thumbnails and favicons: capped caches that never grow unbounded (Settings shows the size). */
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
