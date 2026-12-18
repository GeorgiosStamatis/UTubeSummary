package io.github.utubesummary.data.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.utubesummary.MainActivity
import io.github.utubesummary.R
import io.github.utubesummary.domain.provider.ActiveRequest
import io.github.utubesummary.domain.provider.RequestKind
import io.github.utubesummary.domain.provider.RequestRunner
import io.github.utubesummary.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process and its network connection alive while a summary or a question is running, so Android does not
 * freeze the app after the user leaves it. The ongoing notification (with a Cancel button) is the price Android asks
 * for that; the service stops itself as soon as the last request is done.
 */
class RequestForegroundService : Service() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ServiceEntryPoint {
        fun requestRunner(): RequestRunner
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null
    private lateinit var runner: RequestRunner

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runner = EntryPointAccessors.fromApplication(applicationContext, ServiceEntryPoint::class.java).requestRunner()
        createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            runner.cancelAll()
            return START_NOT_STICKY
        }
        // Android wants startForeground() within seconds of startForegroundService().
        runCatching {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(runner.active.value),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }.onFailure { AppLog.e(TAG, "Foreground service could not start", it) }

        if (watching == null) {
            watching = scope.launch {
                runner.active.collect { active ->
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(active))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(active: List<ActiveRequest>): Notification {
        val first = active.firstOrNull()
        val title = getString(
            if (first?.kind == RequestKind.QUESTION) R.string.notifyWorkQuestion else R.string.notifyWorkSummary
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, RequestForegroundService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_WORK)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(first?.label)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.notifyCancel), cancel)
            .build()
    }

    companion object {
        private const val TAG = "RequestForegroundService"
        const val CHANNEL_WORK = "work"
        const val CHANNEL_RESULT = "result"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_CANCEL = "io.github.utubesummary.action.CANCEL_REQUESTS"

        /** Starts the service; Android may refuse when the app is not allowed to start one, which is only logged. */
        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, RequestForegroundService::class.java))
            }.onFailure { AppLog.e(TAG, "Foreground service not started", it) }
        }

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_WORK,
                    context.getString(R.string.notifyChannelWork),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_RESULT,
                    context.getString(R.string.notifyChannelResult),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
        }
    }
}
