package com.mn.ipcamviewer.alert

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.AiEvent
import com.mn.ipcamviewer.ai.Kind
import com.mn.ipcamviewer.ui.EventsActivity
import com.mn.ipcamviewer.ui.MainActivity
import java.io.File
import java.util.Calendar

/**
 * Phone notifications: a person or a vehicle was seen, a black-listed plate was seen, a camera went
 * offline. They are sent while the app is open and showing the cameras (the AI runs on the live video).
 */
object Alerts {
    private const val CH_DETECT = "detections"
    private const val CH_BLACK = "black_list"
    private const val CH_CAMERA = "camera_offline"
    /** the quiet, always-there notification of the background monitor */
    const val CH_MONITOR = "monitor"
    /** a camera has to stay offline this long before the alert: short drops are normal */
    private const val OFFLINE_AFTER_MS = 60_000L
    /** at most one person / vehicle alert per camera in this time */
    private const val QUIET_MS = 60_000L

    private val main = Handler(Looper.getMainLooper())
    private val lastSent = HashMap<String, Long>()
    private val seenLive = HashSet<String>()
    private val offlineSince = HashMap<String, Long>()
    private val offlineSent = HashSet<String>()

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ipcam", Context.MODE_PRIVATE)

    fun people(c: Context) = prefs(c).getBoolean("alert_people", false)
    fun vehicles(c: Context) = prefs(c).getBoolean("alert_vehicles", false)
    fun offline(c: Context) = prefs(c).getBoolean("alert_offline", false)
    /** -1 = all day */
    fun fromHour(c: Context) = prefs(c).getInt("alert_from", -1)
    fun toHour(c: Context) = prefs(c).getInt("alert_to", -1)

    fun save(c: Context, people: Boolean, vehicles: Boolean, offline: Boolean, from: Int, to: Int) {
        prefs(c).edit().putBoolean("alert_people", people).putBoolean("alert_vehicles", vehicles)
            .putBoolean("alert_offline", offline).putInt("alert_from", from).putInt("alert_to", to).apply()
    }

    fun anyOn(c: Context) = people(c) || vehicles(c) || offline(c)

    fun canPost(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(c).areNotificationsEnabled()
    }

    private fun inHours(c: Context) =
        AlertHours.inside(Calendar.getInstance().get(Calendar.HOUR_OF_DAY), fromHour(c), toHour(c))

    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_DETECT, c.getString(R.string.ch_detections), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_BLACK, c.getString(R.string.ch_black_list), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_CAMERA, c.getString(R.string.ch_camera_offline), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, c.getString(R.string.ch_monitor), NotificationManager.IMPORTANCE_MIN))
    }

    /** a new person, or a vehicle (after its plate was read or could not be read) */
    fun detection(c: Context, e: AiEvent, picture: File?) {
        val on = if (e.kind == Kind.PERSON) people(c) else vehicles(c)
        if (!on || !inHours(c)) return
        // at most one alert per camera per minute (person and vehicle together)
        val key = e.cameraId
        val now = System.currentTimeMillis()
        synchronized(lastSent) {
            if (now - (lastSent[key] ?: 0L) < QUIET_MS) return
            lastSent[key] = now
        }
        val what = if (e.kind == Kind.PERSON) c.getString(R.string.alert_person, e.cameraName)
        else c.getString(R.string.alert_vehicle, e.cameraName)
        val text = if (e.plate.isNotEmpty()) c.getString(R.string.plate) + ": " + EventsActivity.ltr(e.plate) else e.cameraName
        post(c, CH_DETECT, ("d" + e.cameraId + e.kind).hashCode(), what, text, picture, events = true)
    }

    /** a black-listed plate: always sent, at any hour, when the app can post notifications */
    fun blackPlate(c: Context, e: AiEvent, picture: File?) {
        post(
            c, CH_BLACK, ("b" + e.id).hashCode(),
            c.getString(R.string.alert_black, EventsActivity.ltr(e.plate)), e.cameraName, picture, events = true,
        )
    }

    /** called by every camera tile / full-screen player when its state changes (UI thread) */
    fun cameraState(c: Context, id: String, name: String, live: Boolean, down: Boolean, stopped: Boolean) {
        val app = c.applicationContext
        when {
            live -> {
                seenLive.add(id)
                offlineSince.remove(id)
                if (offlineSent.remove(id)) {
                    NotificationManagerCompat.from(app).cancel(("o$id").hashCode())
                    if (offline(app) && inHours(app))
                        post(app, CH_CAMERA, ("o$id").hashCode(), app.getString(R.string.alert_online, name), "", null, events = false)
                }
            }
            down -> {
                // only cameras that worked earlier: a wrong address is not "offline"
                if (id !in seenLive || id in offlineSince) return
                val since = System.currentTimeMillis()
                offlineSince[id] = since
                main.postDelayed({
                    if (offlineSince[id] == since && offline(app) && inHours(app)) {
                        offlineSent.add(id)
                        post(app, CH_CAMERA, ("o$id").hashCode(), app.getString(R.string.alert_offline, name), app.getString(R.string.alert_offline_text), null, events = false)
                    }
                }, OFFLINE_AFTER_MS)
            }
            // stopped on purpose (app in the background, full screen opened): not offline
            stopped -> offlineSince.remove(id)
            // still connecting: keep waiting
        }
    }

    private fun post(c: Context, channel: String, id: Int, title: String, text: String, picture: File?, events: Boolean) {
        if (!canPost(c)) return
        val target = Intent(c, if (events) EventsActivity::class.java else MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(c, id, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_ai)
            .setContentTitle(title)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (text.isNotEmpty()) b.setContentText(text)
        thumb(picture)?.let { b.setLargeIcon(it).setStyle(NotificationCompat.BigPictureStyle().bigPicture(it)) }
        try {
            NotificationManagerCompat.from(c).notify(id, b.build())
        } catch (_: SecurityException) {
            // permission taken back while the app runs
        }
    }

    private fun thumb(f: File?): Bitmap? {
        if (f == null || !f.exists()) return null
        return runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull()
    }
}
