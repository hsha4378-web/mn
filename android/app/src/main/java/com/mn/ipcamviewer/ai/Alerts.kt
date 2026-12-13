package com.mn.ipcamviewer.ai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.ui.EventsActivity
import com.mn.ipcamviewer.ui.PlayerActivity
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/** Notifications: people / vehicles found, black-listed plates, cameras going offline. */
object Alerts {
    const val CH_EVENTS = "events"
    const val CH_ALARM = "alarm"
    const val CH_STATUS = "status"
    const val CH_MONITOR = "monitor"

    // ------------------------------------------------------------------ settings
    private fun prefs(c: Context) = c.getSharedPreferences("ipcam", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("alerts_on", false)
    fun people(c: Context) = prefs(c).getBoolean("alerts_people", true)
    fun vehicles(c: Context) = prefs(c).getBoolean("alerts_vehicles", true)
    fun offline(c: Context) = prefs(c).getBoolean("alerts_offline", true)
    /** hours of the day when notifications are sent: from..to (to may be smaller: over midnight); equal = always */
    fun fromHour(c: Context) = prefs(c).getInt("alerts_from", 0)
    fun toHour(c: Context) = prefs(c).getInt("alerts_to", 0)

    fun save(c: Context, on: Boolean, people: Boolean, vehicles: Boolean, offline: Boolean, from: Int, to: Int) {
        prefs(c).edit().putBoolean("alerts_on", on).putBoolean("alerts_people", people).putBoolean("alerts_vehicles", vehicles)
            .putBoolean("alerts_offline", offline).putInt("alerts_from", from).putInt("alerts_to", to).apply()
    }

    fun inSchedule(c: Context, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean =
        inHours(fromHour(c), toHour(c), hour)

    fun inHours(from: Int, to: Int, hour: Int): Boolean = when {
        from == to -> true
        from < to -> hour in from until to
        else -> hour >= from || hour < to // e.g. 22 → 6
    }

    // ------------------------------------------------------------------ channels
    fun createChannels(c: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_EVENTS, c.getString(R.string.ch_events), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, c.getString(R.string.ch_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        })
        nm.createNotificationChannel(NotificationChannel(CH_STATUS, c.getString(R.string.ch_status), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, c.getString(R.string.ch_monitor), NotificationManager.IMPORTANCE_MIN))
    }

    // ------------------------------------------------------------------ events
    /** last notification per camera and kind: at most one a minute, the rest are in the detections list */
    private val last = ConcurrentHashMap<String, Long>()
    private const val GAP_MS = 60_000L

    /** A new person / vehicle was saved (picture already written). */
    fun onEvent(c: Context, e: AiEvent, image: File) {
        if (!enabled(c) || !inSchedule(c)) return
        val cam = CameraStore.get(c).get(e.cameraId) ?: return
        if (!cam.monitor) return
        if (e.kind == Kind.PERSON && !people(c)) return
        if (e.kind == Kind.VEHICLE && !vehicles(c)) return
        val key = e.cameraId + e.kind
        val now = System.currentTimeMillis()
        if (now - (last[key] ?: 0L) < GAP_MS) return
        last[key] = now
        val what = EventsActivity.labelName(c, e.label) + (if (e.color.isNotEmpty()) " · " + EventsActivity.colorName(c, e.color) else "")
        post(c, CH_EVENTS, e.id.hashCode(), c.getString(R.string.alert_seen, what, e.cameraName), timeText(c, e.time), image, eventsIntent(c))
    }

    /** A black-listed plate was read: always notified (also outside the hours), with an alarm sound. */
    fun onBlacklisted(c: Context, e: AiEvent, note: String, image: File) {
        val text = listOf(e.cameraName, note, timeText(c, e.time)).filter { it.isNotEmpty() }.joinToString(" · ")
        post(c, CH_ALARM, ("bl" + e.id).hashCode(), c.getString(R.string.alert_blacklist, EventsActivity.ltr(e.plate)), text, image, eventsIntent(c))
    }

    fun onOffline(c: Context, cameraId: String, name: String, online: Boolean) {
        if (!enabled(c) || !offline(c)) return
        val title = c.getString(if (online) R.string.alert_online else R.string.alert_offline, name)
        post(c, CH_STATUS, ("st" + cameraId).hashCode(), title, timeText(c, System.currentTimeMillis()), null, playerIntent(c, cameraId))
    }

    private fun timeText(c: Context, t: Long) =
        android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(t))

    private fun eventsIntent(c: Context) = PendingIntent.getActivity(c, 1,
        Intent(c, EventsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun playerIntent(c: Context, id: String) = PendingIntent.getActivity(c, id.hashCode(),
        Intent(c, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun post(c: Context, channel: String, id: Int, title: String, text: String, image: File?, tap: PendingIntent) {
        val nm = NotificationManagerCompat.from(c)
        if (!nm.areNotificationsEnabled()) return
        createChannels(c)
        val b = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setPriority(if (channel == CH_STATUS) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (channel == CH_ALARM) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
        image?.takeIf { it.exists() }?.let { f ->
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.let { bmp ->
                b.setLargeIcon(bmp).setStyle(NotificationCompat.BigPictureStyle().bigPicture(bmp).bigLargeIcon(null as android.graphics.Bitmap?))
            }
        }
        try { nm.notify(id, b.build()) } catch (_: SecurityException) { /* notification permission not given */ }
    }
}
