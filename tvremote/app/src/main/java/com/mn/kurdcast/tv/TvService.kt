package com.mn.kurdcast.tv

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mn.kurdcast.App
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol

/** Keeps the command server running on the TV box and announces it on the network (mDNS). */
class TvService : Service() {
    private var server: TvServer? = null
    private var dial: DialDiscovery? = null
    private var nsd: NsdManager? = null
    private var reg: NsdManager.RegistrationListener? = null
    private var lock: WifiManager.MulticastLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TvHub.init(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, TvHomeActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n: Notification = NotificationCompat.Builder(this, App.CHANNEL)
            .setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.tv_service_running))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, n, type)
        startServer()
        // the box woke up from standby: back to the channels (Live TV mode)
        val f = android.content.IntentFilter(Intent.ACTION_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOn, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(screenOn, f)
        // earlier times Android turned the accessibility service off, kept across restarts
        accLog().takeIf { it.exists() }?.readLines()?.takeLast(10)?.forEach { com.mn.kurdcast.common.Diag.log("acc", it) }
        java.io.File(filesDir, "crash_acc.txt").takeIf { it.exists() }?.let {
            com.mn.kurdcast.common.Diag.log("crash", "accessibility process:\n" + it.readText().take(3000)); it.delete()
        }
        h.post(accWatch)
        h.postDelayed(downloadWatch, 20_000)
    }

    private fun accLog() = java.io.File(filesDir, "acc_events.txt")

    /** Watches the accessibility service: notes when Android turns it off, and turns it back on when allowed. */
    private val accWatch = object : Runnable {
        override fun run() {
            val p = Prefs(this@TvService)
            val on = AccBridge.enabledInSettings(this@TvService)
            if (on) p.sp.edit().putBoolean("acc_seen", true).apply()
            else if (p.sp.getBoolean("acc_seen", false)) {
                p.sp.edit().putBoolean("acc_seen", false).apply()
                val line = java.util.Date().toString() + ": Accessibility was turned off" +
                    (if (java.io.File(filesDir, "crash.txt").exists() || java.io.File(filesDir, "crash_last.txt").exists()) " (a crash is in the log)" else "")
                try { accLog().appendText(line + "\n") } catch (e: Exception) { }
                com.mn.kurdcast.common.Diag.log("acc", line)
                if (AccBridge.repair(this@TvService)) p.sp.edit().putBoolean("acc_seen", true).apply()
            }
            // phones find this TV only while the server answers and its name is announced on the network it is in now
            val ip = com.mn.kurdcast.common.Net.localIp()
            if (server?.isAlive != true) { com.mn.kurdcast.common.Diag.log("server", "not running: started again"); startServer() }
            else if (ip != null && ip != announcedIp) register()
            h.postDelayed(this, 15_000)
        }
    }

    /** A new version put in the TV's Download folder is found within half a minute. */
    private val downloadWatch = object : Runnable {
        override fun run() {
            Thread { try { Updater.scanDownloads(applicationContext) } catch (e: Exception) { com.mn.kurdcast.common.Diag.log("update", "scan: $e") } }.start()
            h.postDelayed(this, 30_000)
        }
    }

    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private val liveRun = Runnable { Thread { TvHub.autoLive() }.start() }
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (!Prefs(c).liveOnStart) return
            h.removeCallbacks(liveRun); h.postDelayed(liveRun, 3000)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (server?.isAlive != true) startServer()
        // just booted: let the launcher settle, then open the last channel
        if (intent?.getBooleanExtra("live", false) == true) { h.removeCallbacks(liveRun); h.postDelayed(liveRun, 7000) }
        return START_STICKY
    }

    private fun startServer() {
        try { server?.stop() } catch (e: Exception) { }
        server = try { TvServer(this, Protocol.PORT).also { it.start(20_000, true) } } catch (e: Exception) { com.mn.kurdcast.common.Diag.log("server", "start failed: $e"); null }
        running = server != null
        register()
        dial?.stop()
        dial = if (running) DialDiscovery(this).also { it.start() } else null
    }

    private var announcedIp: String? = null
    private fun register() {
        unregister()
        announcedIp = com.mn.kurdcast.common.Net.localIp()
        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            lock = wifi.createMulticastLock("kurdcast").apply { setReferenceCounted(false); acquire() }
        } catch (e: Exception) { }
        val info = NsdServiceInfo().apply {
            serviceName = deviceName(this@TvService)
            serviceType = Protocol.NSD_TYPE
            port = Protocol.PORT
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        try {
            nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
            nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l)
            reg = l
        } catch (e: Exception) { }
    }

    private fun unregister() {
        reg?.let { try { nsd?.unregisterService(it) } catch (e: Exception) { } }
        reg = null
        try { lock?.release() } catch (e: Exception) { }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        dial?.stop()
        try { unregisterReceiver(screenOn) } catch (e: Exception) { }
        unregister()
        try { server?.stop() } catch (e: Exception) { }
        running = false
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false

        fun start(ctx: Context, live: Boolean = false) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, TvService::class.java).putExtra("live", live)) } catch (e: Exception) { }
        }

        fun deviceName(ctx: Context): String {
            val n = try { Settings.Global.getString(ctx.contentResolver, "device_name") } catch (e: Exception) { null }
            return n?.takeIf { it.isNotBlank() } ?: (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Prefs(context)
        if (p.role != "tv") {
            if (p.role == "phone" && intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                com.mn.kurdcast.phone.RemoteNotifier.updated(context)
                com.mn.kurdcast.phone.AutoUpdateJob.schedule(context)
                com.mn.kurdcast.phone.AutoUpdateJob.soon(context)
            }
            return
        }
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // just updated: start again, and come back on screen only if KurdCast was there
            TvService.start(context)
            val back = p.sp.getBoolean("tv_front", true) || p.sp.getBoolean("tv_back", false)
            p.sp.edit().putBoolean("tv_back", false).apply()
            if (back) try { context.startActivity(Intent(context, TvHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
            return
        }
        if (p.startOnBoot || p.liveOnStart) TvService.start(context, live = p.liveOnStart)
    }
}
