package io.github.utubesummary.data.provider

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.utubesummary.EXTRA_AUTO_TRIGGER
import io.github.utubesummary.EXTRA_HANDOFF_ID
import io.github.utubesummary.MainActivity
import io.github.utubesummary.R
import io.github.utubesummary.SummaryHandoff
import io.github.utubesummary.data.work.RequestForegroundService
import io.github.utubesummary.domain.provider.ActiveRequest
import io.github.utubesummary.domain.provider.RequestKind
import io.github.utubesummary.domain.provider.RequestObserver
import io.github.utubesummary.domain.repository.UserPreferencesRepository
import io.github.utubesummary.domain.usecase.HistoryAnswer
import io.github.utubesummary.exception.resolveUserErrorMessage
import io.github.utubesummary.model.SummaryOutput
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The Android side of [io.github.utubesummary.domain.provider.RequestRunner]: starts the foreground service while a
 * request runs, and tells the user how it ended when the app is not in front ("ready" or "failed"). Nothing is shown
 * when the app is in front, or when the user turned the notifications off in Settings.
 */
@Singleton
class AndroidRequestObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
) : RequestObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onActiveChanged(active: List<ActiveRequest>) {
        if (active.isNotEmpty()) RequestForegroundService.start(context)
    }

    override fun onFinished(request: ActiveRequest, result: Result<*>?) {
        // Cancelled by the user: nothing to tell.
        if (result == null) return
        scope.launch {
            runCatching { announce(request, result) }
                .onFailure { AppLog.e(TAG, "End notification failed", it) }
        }
    }

    private suspend fun announce(request: ActiveRequest, result: Result<*>) {
        val inFront = withContext(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        if (inFront) return
        if (!userPreferencesRepository.preferencesFlow.first().backgroundNotifications) return
        if (!canNotify()) return

        val value = result.getOrNull()
        val error = result.exceptionOrNull() ?: (value as? HistoryAnswer.Failed)?.error
        RequestForegroundService.createChannels(context)

        val builder = NotificationCompat.Builder(context, RequestForegroundService.CHANNEL_RESULT)
        if (error != null) {
            builder
                .setContentTitle(context.getString(R.string.notifyFailed))
                .setContentText(error.resolveUserErrorMessage { context.getString(it) })
                .setContentIntent(openApp(request, null))
        } else {
            val summary = value as? SummaryOutput
            val title = if (request.kind == RequestKind.SUMMARY) R.string.notifySummaryReady else R.string.notifyAnswerReady
            builder
                .setContentTitle(context.getString(title))
                .setContentText(request.label ?: summary?.title?.takeIf { it.isNotBlank() })
                .setContentIntent(openApp(request, summary))
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_notification)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(RESULT_NOTIFICATION_BASE + request.id.toInt(), notification)
    }

    private fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** A tap opens the app; a finished summary is handed over in memory, as the instant dialog does. */
    private fun openApp(request: ActiveRequest, summary: SummaryOutput?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (summary != null) {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, summary.sourceLink.orEmpty())
                putExtra(EXTRA_AUTO_TRIGGER, false)
                putExtra(
                    EXTRA_HANDOFF_ID,
                    SummaryHandoff.put(SummaryHandoff.Entry(summary, mapOf(summary.length to summary))),
                )
            }
        }
        return PendingIntent.getActivity(
            context,
            request.id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val TAG = "RequestObserver"
        const val RESULT_NOTIFICATION_BASE = 2000
    }
}
