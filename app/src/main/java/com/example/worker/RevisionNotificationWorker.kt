package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class RevisionReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferencesRepository(applicationContext).preferencesFlow.first()
        if (!prefs.notificationsEnabled) return Result.success()

        val db = UpscDatabase.getInstance(applicationContext)
        val today = DateTimeUtils.todayIso()
        val epochDay = DateTimeUtils.currentEpochDay()

        val pendingRevisions = db.plannerDao().getAllTasksSync()
            .count { it.isRevision && !it.isCompleted && it.dateIso <= today }
        val dueFlashcards = db.flashcardDao().getAllCardsSync()
            .count { it.nextReviewEpochDay <= epochDay }

        if (pendingRevisions == 0 && dueFlashcards == 0) {
            return Result.success()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = buildString {
            if (pendingRevisions > 0) append("આજના $pendingRevisions રિવિઝન બાકી છે. ")
            if (dueFlashcards > 0) append("$dueFlashcards ફ્લેશ કાર્ડ્સ રિવિઝન માટે તૈયાર છે.")
        }.trim()

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("My UPSC Journey — દૈનિક રિવિઝન")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "upsc_revision_reminders"
        const val NOTIFICATION_ID = 2026
    }
}

object RevisionNotificationScheduler {
    private const val PERIODIC_WORK_NAME = "upsc_daily_revision_reminder"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                RevisionReminderWorker.CHANNEL_ID,
                "UPSC Revision & Flashcard Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "દૈનિક રિવિઝન અને ફ્લેશકાર્ડ્સ માટે લોકલ રિમાઇન્ડર"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun scheduleDailyCheck(context: Context) {
        val request = PeriodicWorkRequestBuilder<RevisionReminderWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun triggerImmediateCheck(context: Context) {
        val request = OneTimeWorkRequestBuilder<RevisionReminderWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun cancelDailyCheck(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }
}
