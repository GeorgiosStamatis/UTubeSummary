package io.github.utubesummary.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.utubesummary.domain.sync.SyncTrigger
import io.github.utubesummary.domain.usecase.SyncNowUseCase

/**
 * The background job behind the automatic History sync: runs one sync, which stores how it went. It never asks
 * WorkManager to retry: the next trigger (app start, a change) is the retry, so a broken folder cannot make the
 * phone try again and again.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SyncWorkerEntryPoint {
        fun syncNow(): SyncNowUseCase

        fun syncTrigger(): SyncTrigger
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        entryPoint.syncTrigger().onSyncStarting()
        entryPoint.syncNow().invoke()
        return Result.success()
    }
}
