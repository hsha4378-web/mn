package com.fawj3.cardreader.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.fawj3.cardreader.MainActivity
import com.fawj3.cardreader.R

object Jobs {
    const val CHANNEL = "processing"
    fun name(job: Long) = "job-$job"
    fun aiName(job: Long) = "ai-$job"

    fun start(ctx: Context, job: Long) {
        val req = OneTimeWorkRequestBuilder<ProcessWorker>()
            .setInputData(workDataOf("job" to job))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("process")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(name(job), ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    fun startAi(ctx: Context, job: Long) {
        val req = OneTimeWorkRequestBuilder<GeminiWorker>()
            .setInputData(workDataOf("job" to job))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, java.time.Duration.ofSeconds(30))
            .addTag("ai")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(aiName(job), ExistingWorkPolicy.KEEP, req)
    }

    fun stop(ctx: Context, job: Long) {
        WorkManager.getInstance(ctx).cancelUniqueWork(name(job))
        WorkManager.getInstance(ctx).cancelUniqueWork(aiName(job))
    }

    fun stopAll(ctx: Context) = WorkManager.getInstance(ctx).cancelAllWork()

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        }
    }

    fun foregroundInfo(ctx: Context, job: Long, text: String, done: Int, total: Int): ForegroundInfo {
        ensureChannel(ctx)
        val pi = PendingIntent.getActivity(ctx, job.toInt(), Intent(ctx, MainActivity::class.java).putExtra("job", job)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n: Notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(ctx.getString(R.string.notif_title))
            .setContentText(text)
            .setProgress(maxOf(total, 1), done, total == 0)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(pi)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(job.toInt() + 1000, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(job.toInt() + 1000, n)
    }
}
