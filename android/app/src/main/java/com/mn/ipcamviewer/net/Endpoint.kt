package com.mn.ipcamviewer.net

import com.mn.ipcamviewer.data.Camera
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * Each camera can have two addresses: the one inside the home network and one from outside (DDNS, public IP
 * or VPN). The inside address is used while it answers; otherwise the outside one.
 */
object Endpoint {
    private class Choice(val remote: Boolean, val at: Long)
    private val choices = ConcurrentHashMap<String, Choice>()
    private const val KEEP_MS = 60_000L

    fun hasRemote(c: Camera) = c.remoteHost.isNotBlank()

    /** true when the outside address is in use for this camera (decided by [refresh]) */
    fun usingRemote(c: Camera) = hasRemote(c) && choices[c.id]?.remote == true

    /** the decision is old (or missing): call [refresh] on a background thread first */
    fun stale(c: Camera): Boolean {
        if (!hasRemote(c)) return false
        val ch = choices[c.id] ?: return true
        return System.currentTimeMillis() - ch.at > KEEP_MS
    }

    fun forget(id: String) { choices.remove(id) }

    /** forget every decision (the phone moved to another network) */
    fun clear() = choices.clear()

    /** Background thread: checks if the inside address answers. Returns true if the outside one is used. */
    fun refresh(c: Camera): Boolean {
        if (!hasRemote(c)) return false
        val u = runCatching { URI(c.url.trim()) }.getOrNull()
        val host = c.host.ifBlank { u?.host ?: "" }
        val port = when {
            u != null && u.port > 0 -> u.port
            u?.scheme?.startsWith("http") == true -> 80
            else -> 554
        }
        val local = host.isNotEmpty() && reachable(host, port, 900)
        choices[c.id] = Choice(!local, System.currentTimeMillis())
        return !local
    }

    fun reachable(host: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
        true
    } catch (e: java.net.ConnectException) {
        // "refused" means the device is there, only this port is closed
        e.message?.contains("refused", true) == true
    } catch (e: Exception) { false }

    /** the camera as it must be used now: same object when the inside address is in use */
    fun effective(c: Camera): Camera = if (usingRemote(c)) toRemote(c) else c

    /** the camera with every address switched to the outside one */
    fun toRemote(c: Camera): Camera {
        val rh = c.remoteHost.trim()
        return c.copy(
            url = rewrite(c.url, rh, c.remoteRtspPort, c.remoteHttpPort),
            subUrl = rewrite(c.subUrl, rh, c.remoteRtspPort, c.remoteHttpPort),
            onvifXaddr = rewrite(c.onvifXaddr, rh, c.remoteRtspPort, c.remoteHttpPort),
            host = rh,
            onvifPort = if (c.remoteHttpPort > 0) c.remoteHttpPort else c.onvifPort,
        )
    }

    /** replaces host (and port, if an outside port is given) of rtsp:// and http:// addresses */
    fun rewrite(url: String, host: String, rtspPort: Int, httpPort: Int): String {
        if (url.isBlank() || host.isBlank()) return url
        val m = Regex("""^(\w+)://([^/@]*@)?(\[[^\]]+]|[^/:?#]+)(:\d+)?(.*)$""", RegexOption.DOT_MATCHES_ALL).find(url.trim()) ?: return url
        val scheme = m.groupValues[1]
        val creds = m.groupValues[2]
        val oldPort = m.groupValues[4]
        val rest = m.groupValues[5]
        val newPort = when {
            scheme.startsWith("rtsp", true) && rtspPort > 0 -> ":$rtspPort"
            scheme.startsWith("http", true) && httpPort > 0 -> ":$httpPort"
            else -> oldPort
        }
        return "$scheme://$creds$host$newPort$rest"
    }
}
