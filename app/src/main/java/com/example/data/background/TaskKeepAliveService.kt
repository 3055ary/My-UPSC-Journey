package com.example.data.background

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.UpscApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Lightweight dataSync Foreground Service that keeps the app process alive
 * while AI evaluations, PDF/photo translations, PYQ imports, or APK downloads run
 * after the user navigates back or switches apps.
 */
class TaskKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? UpscApplication
        val taskManager = app?.backgroundTaskManager
        taskManager?.ensureNotificationChannel()

        val initialTasks = taskManager?.activeTasks?.value.orEmpty()
        val notification = buildOngoingNotification(this, initialTasks)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
        } else {
            0
        }

        runCatching {
            ServiceCompat.startForeground(
                this,
                BackgroundTaskManager.ONGOING_NOTIFICATION_ID,
                notification,
                fgsType
            )
        }

        if (initialTasks.isEmpty()) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (!observerStarted && taskManager != null) {
            observerStarted = true
            serviceScope.launch {
                taskManager.activeTasks.collectLatest { tasks ->
                    if (tasks.isEmpty()) {
                        stopSelfCleanly()
                    } else {
                        refreshOngoingNotification(this@TaskKeepAliveService, tasks)
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelfCleanly()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        cancelOngoingNotification(this)
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        cancelOngoingNotification(this)
        stopSelf()
    }

    companion object {
        fun createStartIntent(context: Context): Intent =
            Intent(context, TaskKeepAliveService::class.java)

        private fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        private fun buildOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun buildOngoingNotification(
            context: Context,
            tasks: List<AppBackgroundTask>
        ): Notification {
            val (title, detail) = BackgroundTaskManager.computeAggregateNotificationContent(tasks)
            val single = tasks.singleOrNull()
            val determinate = single != null && single.progressTotal > 0
            return NotificationCompat.Builder(context, BackgroundTaskManager.CHANNEL_ID_PROGRESS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(buildOpenAppPendingIntent(context, 4100))
                .apply {
                    if (determinate) {
                        val max = single!!.progressTotal.coerceAtLeast(1)
                        setProgress(max, single.progressCurrent.coerceIn(0, max), false)
                    } else {
                        setProgress(0, 0, true)
                    }
                }
                .build()
        }

        fun refreshOngoingNotification(context: Context, tasks: List<AppBackgroundTask>) {
            if (tasks.isEmpty()) {
                cancelOngoingNotification(context)
                return
            }
            if (!hasNotificationPermission(context)) return
            runCatching {
                NotificationManagerCompat.from(context).notify(
                    BackgroundTaskManager.ONGOING_NOTIFICATION_ID,
                    buildOngoingNotification(context, tasks)
                )
            }
        }

        fun cancelOngoingNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(BackgroundTaskManager.ONGOING_NOTIFICATION_ID)
            }
        }

        fun postCompletionNotification(
            context: Context,
            notifId: Int,
            title: String,
            message: String
        ) {
            if (!hasNotificationPermission(context)) return
            runCatching {
                val notification = NotificationCompat.Builder(context, BackgroundTaskManager.CHANNEL_ID_RESULTS)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(buildOpenAppPendingIntent(context, notifId))
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(context).notify(notifId, notification)
            }
        }
    }
}
