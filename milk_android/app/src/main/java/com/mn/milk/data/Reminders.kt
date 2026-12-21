package com.mn.milk.data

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
import androidx.work.*
import com.mn.milk.MainActivity
import com.mn.milk.R
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val db = MilkDb(ctx)
        val today = LocalDate.now()
        val lines = ArrayList<String>()
        if (db.day(today.toString()) == null) lines += "ئەمڕۆ هێشتا شیرت تۆمار نەکردووە"
        val recent = db.days(today.minusDays(13).toString(), today.toString())
        val stock = buildStock(db.stockItems(), db.stockMoves(), db.feedTotals(), recent, today)
        val alerts = buildAlerts(today, db.cows(), db.health(), db.breeding(), recent.filter { it.date >= today.minusDays(10).toString() }, stock)
        alerts.filter { it.urgent || it.kind == AlertKind.MILK_DROP || it.kind == AlertKind.VACCINE || it.kind == AlertKind.STOCK }
            .forEach { lines += "${it.title} — ${it.detail}" }
        db.close()
        if (lines.isNotEmpty()) Reminders.notify(ctx, lines)
        return Result.success()
    }
}

object Reminders {
    private const val CHANNEL = "daily"
    private const val WORK = "daily-reminder"

    fun schedule(ctx: Context, enabled: Boolean, hour: Int) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) { wm.cancelUniqueWork(WORK); return }
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(hour, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, req)
    }

    fun notify(ctx: Context, lines: List<String>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "بیرخستنەوەی ڕۆژانە", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val style = NotificationCompat.InboxStyle()
        lines.take(6).forEach { style.addLine(it) }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_drop)
            .setContentTitle("شیرەکەم")
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(1, n) }
    }
}
