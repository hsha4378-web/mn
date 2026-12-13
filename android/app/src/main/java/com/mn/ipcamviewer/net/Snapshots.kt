package com.mn.ipcamviewer.net

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mn.ipcamviewer.data.Camera
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * One JPEG picture from a camera without opening the video: used by the background monitor and the
 * home-screen widget. Tries the camera's own picture address (Hikvision ISAPI, Dahua CGI, ONVIF
 * GetSnapshotUri, XMEye), remembers the one that works.
 */
object Snapshots {
    private class Found(val url: String, val at: Long)
    private val found = ConcurrentHashMap<String, Found>()
    private const val RETRY_NONE_MS = 10 * 60_000L

    /** why the last fetch of a camera gave no picture (shown in the widget / monitor) */
    val lastError = ConcurrentHashMap<String, String>()

    /** Background thread only. Null if the camera has no picture address or does not answer. */
    fun fetch(camera: Camera, maxSide: Int = 1280): Bitmap? {
        val c = Endpoint.effective(camera)
        val known = found[c.id]
        if (known != null && known.url.isNotEmpty() && known.url.startsWith(hostPrefix(c))) {
            get(known.url, c)?.let { return scale(it, maxSide) }
            found.remove(c.id)
        } else if (known != null && known.url.isEmpty() && System.currentTimeMillis() - known.at < RETRY_NONE_MS) {
            return null
        }
        for (u in candidates(c)) {
            val r = runCatching { Http.request(u, c.username, c.password, timeoutMs = 7000) }.getOrNull() ?: continue
            if (r.code == 401) { lastError[c.id] = "HTTP 401 (user / password)"; break } // no more tries: lockout
            val b = r.body?.takeIf { r.code in 200..299 && looksJpeg(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: continue
            found[c.id] = Found(u, System.currentTimeMillis())
            lastError.remove(c.id)
            return scale(b, maxSide)
        }
        // ONVIF: ask the camera for its picture address
        onvifSnapshot(c)?.let { u ->
            get(u, c)?.let { b -> found[c.id] = Found(u, System.currentTimeMillis()); lastError.remove(c.id); return scale(b, maxSide) }
        }
        found[c.id] = Found("", System.currentTimeMillis())
        lastError.putIfAbsent(c.id, "no picture address (JPEG) on this camera")
        return null
    }

    private fun hostPrefix(c: Camera): String {
        val h = c.host.ifBlank { runCatching { URI(c.url.trim()).host }.getOrNull() ?: "" }
        return "http://$h"
    }

    private fun get(u: String, c: Camera): Bitmap? {
        val r = runCatching { Http.request(u, c.username, c.password, timeoutMs = 7000) }.getOrNull() ?: return null
        if (r.code == 401) { lastError[c.id] = "HTTP 401 (user / password)"; return null }
        return r.body?.takeIf { r.code in 200..299 && looksJpeg(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    private fun looksJpeg(b: ByteArray) = b.size > 100 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()

    private fun scale(b: Bitmap, maxSide: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        return if (m > maxSide) Bitmap.createScaledBitmap(b, b.width * maxSide / m, b.height * maxSide / m, true) else b
    }

    /** picture addresses to try, most likely first */
    fun candidates(c: Camera): List<String> {
        val host = c.host.ifBlank { runCatching { URI(c.url.trim()).host }.getOrNull() ?: "" }
        if (host.isEmpty()) return emptyList()
        val ports = listOf(c.onvifPort, 80).filter { it > 0 && it != 8899 && it != 2020 }.distinct()
        val out = mutableListOf<String>()
        val url = c.url.lowercase()
        Hikvision.channelId(c.url)?.let { id -> ports.forEach { p -> out += Hikvision.pictureUrl(host, p, id) } }
        if (url.contains("cam/realmonitor") || c.brand == "dahua") {
            val ch = Regex("channel=(\\d+)").find(url)?.groupValues?.get(1) ?: c.channel.toString()
            ports.forEach { p -> out += "http://$host:$p/cgi-bin/snapshot.cgi?channel=$ch" }
        }
        if (c.brand == "xmeye" || url.contains("user=")) {
            val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
            out += "http://$host/webcapture.jpg?command=snap&channel=${(c.channel - 1).coerceAtLeast(0)}&user=${enc(c.username)}&password=${enc(c.password)}"
        }
        if (url.startsWith("http") && (url.contains(".jpg") || url.contains("snapshot") || url.contains("image"))) out += c.url.trim()
        return out.distinct()
    }

    private fun onvifSnapshot(c: Camera): String? = runCatching {
        val o = OnvifClient(c.host, c.onvifPort, c.username, c.password, c.onvifXaddr)
        o.connect()
        val token = c.ptzProfile.ifEmpty { o.sortedProfiles().firstOrNull()?.token ?: "" }
        if (token.isEmpty()) null else o.snapshotUri(token).takeIf { it.startsWith("http") }
    }.getOrNull()
}
