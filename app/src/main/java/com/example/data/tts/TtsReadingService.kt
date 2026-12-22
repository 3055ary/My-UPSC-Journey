package com.example.data.tts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.UpscApplication

/**
 * Keeps the reading session visible **outside the app**: an ongoing low-priority
 * notification (status bar / lock screen / shade) with play-pause, replay and
 * stop controls, running as a `mediaPlayback` foreground service so reading
 * survives leaving the app.
 *
 * Crash-safe on Android 12+: the service is started at most once (on the user's
 * tap, while the app is foreground); every later refresh only re-posts the
 * notification. If a background FGS start is still refused, a plain
 * notification with working (user-initiated) actions is shown instead.
 */
class TtsReadingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val wasRunning = running
        running = true
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
        val position = intent?.getStringExtra(EXTRA_POSITION) ?: ""
        val paused = intent?.getBooleanExtra(EXTRA_PAUSED, false) ?: false
        // startForegroundService() contract: go foreground before anything else.
        ensureForeground(buildNotification(title, position, paused))

        val manager = (application as? UpscApplication)?.ttsManager
        when (intent?.action) {
            ACTION_PAUSE -> manager?.pause()
            ACTION_RESUME -> manager?.resume()
            ACTION_REPLAY -> manager?.replay()
            ACTION_STOP -> {
                manager?.stopFromNotification()
                shutdown()
            }
            ACTION_HIDE -> shutdown()
            else -> {
                // A stale control intent after the notification is gone: act, then leave.
                if (!wasRunning && intent?.action != null && intent.action != ACTION_SHOW) shutdown()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun ensureForeground(notification: android.app.Notification) {
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } catch (e: Exception) {
            // Older platform / missing type — plain foreground still shows the notification.
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (e2: Exception) {
                running = false
            }
        }
    }

    private fun shutdown() {
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(title: String, position: String, paused: Boolean): android.app.Notification =
        Companion.buildNotification(this, title, position, paused)

    companion object {
        const val ACTION_SHOW = "com.example.tts.action.SHOW"
        const val ACTION_PAUSE = "com.example.tts.action.PAUSE"
        const val ACTION_RESUME = "com.example.tts.action.RESUME"
        const val ACTION_REPLAY = "com.example.tts.action.REPLAY"
        const val ACTION_STOP = "com.example.tts.action.STOP"
        const val ACTION_HIDE = "com.example.tts.action.HIDE"
        private const val CHANNEL_ID = "tts_reading"
        private const val NOTIFICATION_ID = 0x71510
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_POSITION = "position"
        private const val EXTRA_PAUSED = "paused"

        @Volatile
        private var running = false

        /**
         * Show/refresh the ongoing reading notification. The service is started
         * only once (first show, user-initiated / foreground); afterwards the
         * notification is updated in place — a repeated background
         * `startForegroundService` would crash on Android 12+.
         */
        fun show(context: Context, title: String, position: String, paused: Boolean) {
            val notification = buildNotification(context, title, position, paused)
            if (running) {
                runCatching {
                    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                }
                return
            }
            running = true
            val intent = Intent(context, TtsReadingService::class.java).apply {
                action = ACTION_SHOW
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_POSITION, position)
                putExtra(EXTRA_PAUSED, paused)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                // Background start refused (Android 12+): plain notification
                // instead — its actions still work because taps are exempt.
                runCatching {
                    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                }
            }
        }

        /** Hide the notification without touching playback (settings toggle off). */
        fun hide(context: Context) {
            if (!running) return
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TtsReadingService::class.java).apply { action = ACTION_HIDE }
                )
            } catch (e: Exception) {
                running = false
                runCatching { context.stopService(Intent(context, TtsReadingService::class.java)) }
                runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
            }
        }

        /** Stop reading and remove the notification (UI stop / session finished). */
        fun requestStop(context: Context) {
            if (!running) return
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TtsReadingService::class.java).apply { action = ACTION_STOP }
                )
            } catch (e: Exception) {
                running = false
                runCatching { context.stopService(Intent(context, TtsReadingService::class.java)) }
                runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
            }
        }

        /** Builds the reading notification (shared by the service and fallbacks). */
        fun buildNotification(
            context: Context,
            title: String,
            position: String,
            paused: Boolean
        ): android.app.Notification {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    // LOW importance: no sound/heads-up — the TTS voice is the audio.
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "વાંચન", NotificationManager.IMPORTANCE_LOW)
                    )
                }
            }
            val openApp = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val contentIntent = openApp?.let {
                PendingIntent.getActivity(
                    context, 0, it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            fun actionIntent(action: String): PendingIntent {
                val intent = Intent(context, TtsReadingService::class.java).setAction(action)
                return PendingIntent.getService(
                    context,
                    action.hashCode(),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(position)
                .setSubText(context.getString(R.string.app_name))
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .addAction(
                    if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                    if (paused) "ચાલુ કરો" else "અટકાવો",
                    actionIntent(if (paused) ACTION_RESUME else ACTION_PAUSE)
                )
                .addAction(android.R.drawable.ic_menu_rotate, "શરૂથી", actionIntent(ACTION_REPLAY))
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "બંધ કરો",
                    actionIntent(ACTION_STOP)
                )
                .build()
        }
    }
}
