package com.mn.notes.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mn.notes.R
import com.mn.notes.ui.EditorActivity

object Reminders {
    const val CHANNEL = "reminders"

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, c.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH)
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun pending(c: Context, id: Long) = PendingIntent.getBroadcast(
        c, id.toInt(), Intent(c, ReminderReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, n: Note) {
        if (n.id == 0L) return
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pending(c, n.id)
        if (n.reminder > System.currentTimeMillis() && n.trashed == 0L) {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.reminder, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.reminder, pi)
        } else am.cancel(pi)
    }

    fun rescheduleAll(c: Context) = Db.all().forEach { schedule(c, it) }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0)
        val n = Db.get(id) ?: return
        if (n.trashed != 0L) return
        n.reminder = 0
        Db.save(n, touch = false)
        val open = PendingIntent.getActivity(
            c, id.toInt(),
            Intent(c, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = if (n.locked) c.getString(R.string.locked_preview) else
            (if (n.isChecklist) Checklist.parse(n.body).filter { !it.checked }.joinToString("\n") { "☐ " + it.text } else n.body)
        val notif = NotificationCompat.Builder(c, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(n.title.ifBlank { c.getString(R.string.reminder) })
            .setContentText(text.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.take(1000)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(c).notify(id.toInt(), notif)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED)
            Reminders.rescheduleAll(c)
    }
}
