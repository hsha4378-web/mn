package com.mn.ipcamviewer.service

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.AiWatcher
import com.mn.ipcamviewer.alert.Alerts
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.Endpoint
import com.mn.ipcamviewer.net.Snapshots
import com.mn.ipcamviewer.ui.MainActivity
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Watches the chosen cameras in the background, also with the app closed:
 * - every few seconds a picture (JPEG) is taken and the AI looks for people and vehicles
 * - every 30 s the camera's address is checked: a notification when it goes offline / comes back
 * Cameras open in the app's player are left to the player (no double detections).
 */
class MonitorService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(4)
    private val watchers = ConcurrentHashMap<String, AiWatcher>()
    private val frames = ConcurrentHashMap<String, Bitmap>()
    private val busy: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val online = ConcurrentHashMap<String, Boolean>()
    private val fails = ConcurrentHashMap<String, Int>()
    private var lastStatusCheck = 0L
    private var running = false

    private val loop = object : Runnable {
        override fun run() {
            if (!running) return
            val cams = watched(this@MonitorService)
            if (cams.isEmpty() || !Alerts.anyOn(this@MonitorService)) { stopSelf(); return }
            val now = System.currentTimeMillis()
            val checkStatus = now - lastStatusCheck > STATUS_EVERY_MS
            if (checkStatus) lastStatusCheck = now
            for (cam in cams) {
                if (checkStatus) pool.execute { checkOnline(cam) }
                if (cam.aiEnabled && !AiWatcher.isLive(cam.id) && online[cam.id] != false && busy.add(cam.id)) {
                    pool.execute { try { analyse(cam) } finally { busy.remove(cam.id) } }
                }
            }
            updateNotification(cams.size)
            main.postDelayed(this, PICTURE_EVERY_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Alerts.createChannels(this)
        val n = buildNotification(watched(this).size)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTE_ID, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running) {
            running = true
            main.post(loop)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun analyse(cam: Camera) {
        val bmp = Snapshots.fetch(cam, 1920) ?: return
        frames[cam.id] = bmp
        val w = watchers.getOrPut(cam.id) {
            AiWatcher(applicationContext, { cam.id }, { cam.name },
                { gw, gh -> frames[cam.id]?.let { b -> if (gw == b.width && gh == b.height) b else Bitmap.createScaledBitmap(b, gw, gh, true) } },
                { frames[cam.id]?.let { it.width to it.height } ?: (0 to 0) },
                { }, { CameraStore.get(applicationContext).get(cam.id)?.zones ?: "" }, foreground = false)
        }
        main.post { w.tick() }
    }

    private fun checkOnline(cam: Camera) {
        if (Endpoint.stale(cam)) Endpoint.refresh(cam)
        val c = Endpoint.effective(cam)
        val u = runCatching { URI(c.url.trim()) }.getOrNull()
        val host = c.host.ifBlank { u?.host ?: "" }
        if (host.isEmpty()) return
        val port = when { u != null && u.port > 0 -> u.port; u?.scheme?.startsWith("http") == true -> 80; else -> 554 }
        val ok = Endpoint.reachable(host, port, 3000)
        val n = if (ok) 0 else (fails[cam.id] ?: 0) + 1
        fails[cam.id] = n
        val was = online[cam.id]
        val now = if (ok) true else if (n >= 2) false else was ?: true // two failed checks in a row = offline
        online[cam.id] = now
        // a camera open in the app reports its own state
        if (was != now && !AiWatcher.isLive(cam.id)) main.post { Alerts.cameraState(this, cam.id, cam.name, live = now, down = !now, stopped = false) }
    }

    private fun buildNotification(count: Int) = NotificationCompat.Builder(this, Alerts.CH_MONITOR)
        .setSmallIcon(R.drawable.ic_notify)
        .setContentTitle(getString(R.string.monitor_running))
        .setContentText(getString(R.string.monitor_cameras, count))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private var shownCount = -1
    private fun updateNotification(count: Int) {
        if (count == shownCount) return
        shownCount = count
        runCatching { getSystemService(android.app.NotificationManager::class.java).notify(NOTE_ID, buildNotification(count)) }
    }

    companion object {
        private const val NOTE_ID = 7001
        private const val PICTURE_EVERY_MS = 3000L
        private const val STATUS_EVERY_MS = 30_000L

        fun watched(c: Context): List<Camera> = CameraStore.get(c).cameras.filter { it.monitor }.map { it.copy() }

        /** starts or stops the service to match the settings */
        fun sync(c: Context) {
            val want = Alerts.anyOn(c) && watched(c).isNotEmpty()
            val i = Intent(c, MonitorService::class.java)
            if (want) {
                try { ContextCompat.startForegroundService(c, i) } catch (e: Exception) { Log.w("MonitorService", "start", e) }
            } else c.stopService(i)
        }
    }

    /** starts the monitor again after the phone restarts */
    class Boot : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) sync(context)
        }
    }
}
