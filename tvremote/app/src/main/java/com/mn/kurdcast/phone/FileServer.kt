package com.mn.kurdcast.phone

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mn.kurdcast.App
import com.mn.kurdcast.R
import com.mn.kurdcast.common.FileSlice
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import fi.iki.elonen.NanoHTTPD
import java.io.FileInputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Serves a video chosen on the phone to the TV over Wi-Fi (with seeking: HTTP Range). */
class FileServer(private val ctx: Context) : NanoHTTPD(Protocol.FILE_PORT) {
    /**
     * [fd] is opened while the app may read the file, and stays open: the permission another app gives with
     * "Share" ends as soon as the share screen closes, but the TV asks again at every jump in the film.
     */
    class Shared(val uri: Uri, val size: Long, val mime: String, private val fd: ParcelFileDescriptor?, val playlist: (() -> String)? = null) {
        val channel = if (fd != null) FileInputStream(fd.fileDescriptor).channel else null
        fun close() { try { channel?.close() } catch (e: Exception) { }; try { fd?.close() } catch (e: Exception) { } }
    }

    override fun serve(s: IHTTPSession): Response {
        val id = s.uri.removePrefix("/f/").substringBefore('/')
        val f = files[id] ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "gone")
        if (f.playlist != null && s.uri.endsWith(".m3u8")) {
            keepAwake(ctx)
            return newFixedLengthResponse(Response.Status.OK, "application/vnd.apple.mpegurl", f.playlist.invoke()).also { it.addHeader("Cache-Control", "no-store") }
        }
        // a copy that is still being made grows
        val size = if (f.playlist != null) try { f.channel?.size() ?: 0 } catch (e: Exception) { 0 } else f.size
        val range = UrlUtil.parseRange(s.headers["range"], size)
        return try {
            val ch = f.channel
            keepAwake(ctx)
            val r = if (ch == null) {
                // not a plain file (some cloud apps): from the start only
                newChunkedResponse(Response.Status.OK, f.mime, ctx.contentResolver.openInputStream(f.uri) ?: throw IllegalStateException())
            } else if (range != null) {
                val n = range.last - range.first + 1
                newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, f.mime, FileSlice(ch, range.first, n) { keepAwake(ctx) }, n).also {
                    it.addHeader("Content-Range", "bytes ${range.first}-${range.last}/$size")
                }
            } else newFixedLengthResponse(Response.Status.OK, f.mime, FileSlice(ch, 0, size) { keepAwake(ctx) }, size)
            if (ch != null) r.addHeader("Accept-Ranges", "bytes")
            r
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.toString())
        }
    }

    companion object {
        private val files = ConcurrentHashMap<String, Shared>()
        private var server: FileServer? = null
        val active get() = server?.isAlive == true && files.isNotEmpty()

        // ---------- the phone must not doze off while the TV reads ----------
        private const val AWAKE = 3 * 60_000L
        private val main = Handler(Looper.getMainLooper())
        private var cpu: PowerManager.WakeLock? = null
        private var wifi: WifiManager.WifiLock? = null
        @Volatile private var touched = 0L
        private val letSleep = Runnable { sleep() }

        /** Holds the processor and the Wi-Fi for three more minutes, also with the screen off. */
        fun keepAwake(ctx: Context) {
            val now = SystemClock.elapsedRealtime()
            if (touched != 0L && now - touched < 15_000) return
            touched = now
            synchronized(this) {
                try {
                    val c = cpu ?: (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kurdcast:file").also { it.setReferenceCounted(false); cpu = it }
                    c.acquire(AWAKE)
                    @Suppress("DEPRECATION")
                    val w = wifi ?: (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "kurdcast:file").also { it.setReferenceCounted(false); wifi = it }
                    if (!w.isHeld) w.acquire()
                } catch (e: Exception) { com.mn.kurdcast.common.Diag.log("file", "awake: $e") }
            }
            main.removeCallbacks(letSleep); main.postDelayed(letSleep, AWAKE)
        }

        private fun sleep() {
            main.removeCallbacks(letSleep)
            synchronized(this) {
                touched = 0
                try { cpu?.let { if (it.isHeld) it.release() }; wifi?.let { if (it.isHeld) it.release() } } catch (e: Exception) { }
            }
        }

        /** Starts serving [uri]; returns the address the TV should open, or null without Wi-Fi. */
        fun share(ctx: Context, uri: Uri, nameOverride: String? = null): Pair<String, String>? {
            val ip = Net.localIp() ?: return null
            var name = "video.mp4"; var size = -1L
            try {
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                        c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
                    }
                }
            } catch (e: Exception) { }
            if (nameOverride != null) name = nameOverride
            if (size <= 0 && uri.scheme == "file") size = java.io.File(uri.path.orEmpty()).length()
            var fd = try { ctx.contentResolver.openFileDescriptor(uri, "r") } catch (e: Exception) { com.mn.kurdcast.common.Diag.log("file", "open: $e"); null }
            // a real file knows its own size; a pipe does not, and cannot jump
            val real = fd?.statSize ?: -1
            if (real > 0) size = real else { try { fd?.close() } catch (e: Exception) { }; fd = null }
            val mime = ctx.contentResolver.getType(uri) ?: "video/mp4"
            val id = (files.size + 1).toString() + "x" + System.currentTimeMillis().toString(36)
            files[id] = Shared(uri, size, mime, fd)
            begin(ctx)
            return address(ip, id, name) to name
        }

        /** Serves a film in parts, also while it is still being made: [playlist] tells what is there. */
        fun shareParts(ctx: Context, file: java.io.File, playlist: () -> String): String? {
            val ip = Net.localIp() ?: return null
            val fd = try { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) } catch (e: Exception) { return null }
            val id = (files.size + 1).toString() + "x" + System.currentTimeMillis().toString(36)
            files[id] = Shared(Uri.fromFile(file), file.length(), "video/mp4", fd, playlist)
            begin(ctx)
            return address(ip, id, "video.m3u8")
        }

        private fun address(ip: String, id: String, name: String) =
            "http://$ip:${Protocol.FILE_PORT}/f/$id/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")

        private fun begin(ctx: Context) {
            synchronized(this) {
                if (server?.isAlive != true) server = FileServer(ctx.applicationContext).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true) }
            }
            ContextCompat.startForegroundService(ctx, Intent(ctx, FileShareService::class.java))
        }

        fun stop(ctx: Context) {
            if (VideoShrink.busy) VideoShrink.cancel(ctx.applicationContext)
            synchronized(this) { server?.stop(); server = null }
            files.values.forEach { it.close() }
            files.clear()
            sleep()
            ctx.stopService(Intent(ctx, FileShareService::class.java))
        }
    }
}

/** Keeps the phone app alive while the TV plays a video from the phone. */
class FileShareService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { FileServer.stop(this); stopSelf(); return START_NOT_STICKY }
        val n = build(this)
        shown = true
        ServiceCompat.startForeground(this, 2, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        return START_NOT_STICKY
    }

    override fun onDestroy() { shown = false; super.onDestroy() }

    companion object {
        private var shown = false

        /** Shows how far the lighter copy is. */
        fun refresh(ctx: Context) {
            if (shown) try { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).notify(2, build(ctx)) } catch (e: Exception) { }
        }

        private fun build(ctx: Context): android.app.Notification {
            val stop = android.app.PendingIntent.getService(ctx, 1, Intent(ctx, FileShareService::class.java).setAction("stop"), android.app.PendingIntent.FLAG_IMMUTABLE)
            val open = android.app.PendingIntent.getActivity(ctx, 2, Intent(ctx, com.mn.kurdcast.LaunchActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
            val b = NotificationCompat.Builder(ctx, App.CHANNEL)
                .setSmallIcon(R.drawable.ic_cast)
                .setContentTitle(ctx.getString(R.string.file_sharing))
                .setContentText(VideoShrink.text(ctx) ?: ctx.getString(R.string.file_sharing_text))
                .setContentIntent(open).setOnlyAlertOnce(true)
                .addAction(0, ctx.getString(R.string.stop), stop)
                .setOngoing(true)
            if (VideoShrink.busy) b.setProgress(100, VideoShrink.pct, VideoShrink.pct == 0)
            return b.build()
        }
    }
}
