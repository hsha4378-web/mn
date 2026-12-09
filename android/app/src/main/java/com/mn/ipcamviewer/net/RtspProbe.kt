package com.mn.ipcamviewer.net

import android.graphics.BitmapFactory
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Base64

data class StreamInfo(
    val url: String, val width: Int = 0, val height: Int = 0, val codec: String = "", val source: String = "",
) {
    val pixels get() = width * height
    val resolution get() = if (width > 0) "${width}×$height" else "?"
}

object RtspProbe {
    class Describe(val status: Int, val sdp: String)

    /** RTSP DESCRIBE with Basic/Digest auth. status -1 = connection error. */
    fun describe(url: String, user: String, pass: String, timeoutMs: Int = 3000): Describe {
        val u = try { URI(url) } catch (e: Exception) { return Describe(-1, "") }
        if (!u.scheme.equals("rtsp", true) || u.host == null) return Describe(-1, "")
        val port = if (u.port > 0) u.port else 554

        fun send(auth: String, cseq: Int): Triple<Int, List<String>, String> {
            Socket().use { s ->
                s.connect(InetSocketAddress(u.host, port), timeoutMs)
                s.soTimeout = timeoutMs
                val msg = "DESCRIBE $url RTSP/1.0\r\nCSeq: $cseq\r\nAccept: application/sdp\r\nUser-Agent: IPCamViewer\r\n$auth\r\n"
                s.getOutputStream().write(msg.toByteArray())
                val inp = s.getInputStream()
                val data = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var headEnd = -1
                var contentLength = 0
                while (data.size() < 262144) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    data.write(buf, 0, n)
                    val txt = data.toString("ISO-8859-1")
                    if (headEnd < 0) {
                        headEnd = txt.indexOf("\r\n\r\n")
                        if (headEnd >= 0) {
                            contentLength = Regex("(?im)^content-length:\\s*(\\d+)").find(txt.substring(0, headEnd))
                                ?.groupValues?.get(1)?.toInt() ?: 0
                        }
                    }
                    if (headEnd >= 0 && data.size() >= headEnd + 4 + contentLength) break
                }
                val txt = data.toString("ISO-8859-1")
                val he = txt.indexOf("\r\n\r\n").let { if (it < 0) txt.length else it }
                val lines = txt.substring(0, he).split("\r\n")
                val status = Regex("RTSP/\\d\\.\\d\\s+(\\d+)").find(lines.firstOrNull() ?: "")?.groupValues?.get(1)?.toInt() ?: -1
                val challenges = lines.filter { it.startsWith("WWW-Authenticate:", true) }.map { it.substringAfter(':').trim() }
                val body = if (he + 4 <= txt.length) txt.substring(he + 4) else ""
                return Triple(status, challenges, body)
            }
        }

        return try {
            var (st, ch, body) = send("", 1)
            NetLog.add(u.host, "RTSP DESCRIBE $url → $st" + (if (st == 401) "  [offered: ${NetLog.describeChallenges(Http.splitChallenges(ch))}]" else ""), "RTSP $st")
            if (st == 401 && user.isNotEmpty()) {
                val h = Http.authHeader(ch, "DESCRIBE", url, user, pass)
                if (h != null) {
                    val r = send("Authorization: $h\r\n", 2)
                    st = r.first; body = r.third
                    NetLog.add(u.host, "RTSP DESCRIBE $url  (sent ${Http.lastAuthUsed}) → $st", "RTSP $st")
                } else NetLog.add(u.host, "RTSP: cannot answer the login request (${Http.lastAuthUsed})", "RTSP auth unsupported")
            }
            Describe(st, body)
        } catch (e: Exception) {
            NetLog.add(u.host, "RTSP DESCRIBE $url → ${e.javaClass.simpleName}: ${e.message}", "RTSP ${e.javaClass.simpleName}")
            Describe(-1, "")
        }
    }

    /** Resolution + codec of the video track described by an SDP. */
    fun parseSdp(sdp: String): Triple<Int, Int, String> {
        var codec = ""
        var w = 0
        var h = 0
        var inVideo = false
        for (raw in sdp.lines()) {
            val line = raw.trim()
            if (line.startsWith("m=")) inVideo = line.startsWith("m=video")
            if (!inVideo && !line.startsWith("a=x-dimensions")) continue
            Regex("a=rtpmap:\\d+\\s+([A-Za-z0-9-]+)/").find(line)?.let { if (codec.isEmpty()) codec = it.groupValues[1].uppercase() }
            Regex("a=x-dimensions:\\s*(\\d+),\\s*(\\d+)").find(line)?.let { w = it.groupValues[1].toInt(); h = it.groupValues[2].toInt() }
            Regex("a=framesize:\\d+\\s+(\\d+)-(\\d+)").find(line)?.let { w = it.groupValues[1].toInt(); h = it.groupValues[2].toInt() }
            val dec = Base64.getDecoder()
            Regex("sprop-parameter-sets=([^;,\\s]+)").find(line)?.let { m ->
                runCatching { SpsParser.h264(dec.decode(m.groupValues[1])) }.getOrNull()?.let { w = it.first; h = it.second }
            }
            Regex("sprop-sps=([^;\\s]+)").find(line)?.let { m ->
                runCatching { SpsParser.h265(dec.decode(m.groupValues[1])) }.getOrNull()?.let { w = it.first; h = it.second }
            }
        }
        return Triple(w, h, codec)
    }

    /** Check one URL. Returns null when the stream does not exist. authFailed is set on 401. */
    fun check(url: String, user: String, pass: String, authFailed: (() -> Unit)? = null): StreamInfo? {
        val low = url.lowercase()
        if (low.startsWith("rtsp://")) {
            val d = describe(url, user, pass)
            if (d.status == 401) authFailed?.invoke()
            if (d.status != 200) return null
            val (w, h, codec) = parseSdp(d.sdp)
            return StreamInfo(url, w, h, codec, "probe")
        }
        if (low.startsWith("http://") || low.startsWith("https://")) {
            val ct = try { Http.request(url, user, pass, readBody = false, timeoutMs = 4000) } catch (e: Exception) { return null }
            if (ct.code == 401) authFailed?.invoke()
            if (ct.code !in 200..299) return null
            val type = ct.contentType.lowercase()
            if (type.startsWith("image/")) {
                val body = runCatching { Http.request(url, user, pass, timeoutMs = 5000).body }.getOrNull() ?: return null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(body, 0, body.size, o)
                return StreamInfo(url, o.outWidth.coerceAtLeast(0), o.outHeight.coerceAtLeast(0), "JPEG", "snapshot")
            }
            return StreamInfo(url, 0, 0, if ("multipart" in type) "MJPEG" else type, "http")
        }
        return StreamInfo(url, 0, 0, "", "")
    }
}
