package com.mn.kurdcast.phone

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mn.kurdcast.App
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import fi.iki.elonen.NanoHTTPD
import java.io.FileInputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Serves a video chosen on the phone to the TV over Wi-Fi (with seeking: HTTP Range). */
class FileServer(private val ctx: Context) : NanoHTTPD(Protocol.FILE_PORT) {
    class Shared(val uri: Uri, val name: String, val size: Long, val mime: String)

    override fun serve(s: IHTTPSession): Response {
        val id = s.uri.removePrefix("/f/").substringBefore('/')
        val f = files[id] ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "gone")
        val range = UrlUtil.parseRange(s.headers["range"], f.size)
        return try {
            val pfd = ctx.contentResolver.openFileDescriptor(f.uri, "r") ?: throw IllegalStateException()
            val input = FileInputStream(pfd.fileDescriptor)
            val r = if (range != null && f.size > 0) {
                input.channel.position(range.first)
                newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, f.mime, AutoCloseStream(input, pfd), range.last - range.first + 1).also {
                    it.addHeader("Content-Range", "bytes ${range.first}-${range.last}/${f.size}")
                }
            } else newFixedLengthResponse(Response.Status.OK, f.mime, AutoCloseStream(input, pfd), f.size)
            r.addHeader("Accept-Ranges", "bytes")
            r
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.toString())
        }
    }

    private class AutoCloseStream(val inner: FileInputStream, val pfd: android.os.ParcelFileDescriptor) : java.io.InputStream() {
        override fun read() = inner.read()
        override fun read(b: ByteArray, off: Int, len: Int) = inner.read(b, off, len)
        override fun close() { try { inner.close() } finally { pfd.close() } }
    }

    companion object {
        private val files = ConcurrentHashMap<String, Shared>()
        private var server: FileServer? = null
        val active get() = server?.isAlive == true && files.isNotEmpty()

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
            if (size <= 0) size = try { ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1 } catch (e: Exception) { -1 }
            val mime = ctx.contentResolver.getType(uri) ?: "video/mp4"
            val id = (files.size + 1).toString() + "x" + System.currentTimeMillis().toString(36)
            files[id] = Shared(uri, name, size, mime)
            synchronized(this) {
                if (server?.isAlive != true) server = FileServer(ctx.applicationContext).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true) }
            }
            ContextCompat.startForegroundService(ctx, Intent(ctx, FileShareService::class.java))
            return "http://$ip:${Protocol.FILE_PORT}/f/$id/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20") to name
        }

        fun stop(ctx: Context) {
            synchronized(this) { server?.stop(); server = null }
            files.clear()
            ctx.stopService(Intent(ctx, FileShareService::class.java))
        }
    }
}

/** Keeps the phone app alive while the TV plays a video from the phone. */
class FileShareService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { FileServer.stop(this); stopSelf(); return START_NOT_STICKY }
        val stop = android.app.PendingIntent.getService(this, 1, Intent(this, FileShareService::class.java).setAction("stop"),
            android.app.PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, App.CHANNEL)
            .setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(getString(R.string.file_sharing))
            .setContentText(getString(R.string.file_sharing_text))
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true).build()
        ServiceCompat.startForeground(this, 2, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        return START_NOT_STICKY
    }
}
