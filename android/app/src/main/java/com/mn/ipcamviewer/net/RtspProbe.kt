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

    /** the last login challenge a camera sent (its realm tells the brand: Hikvision / Dahua lock logins) */
    @Volatile var lastChallenge = ""

    /** RTSP DESCRIBE with Basic/Digest auth. status -1 = connection error. */
    fun describe(url: String, user: String, pass: String, timeoutMs: Int = 3000): Describe {
        val u = try { URI(url) } catch (e: Exception) { return Describe(-1, "") }
        if (!u.scheme.equals("rtsp", true) || u.host == null) return Describe(-1, "")
        val port = if (u.port > 0) u.port else 554

        /** one request / answer on an open connection (the login answer must use the SAME connection:
         *  many cameras tie the Digest nonce to it and refuse a correct password on a new connection) */
        fun exchange(s: Socket, auth: String, cseq: Int): Triple<Int, List<String>, String> {
            run {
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

        fun open(): Socket = Socket().apply { connect(InetSocketAddress(u.host, port), timeoutMs); soTimeout = timeoutMs }

        var sock: Socket? = null
        return try {
            sock = open()
            var (st, ch, body) = exchange(sock, "", 1)
            if (st == 401) lastChallenge = ch.joinToString(" | ")
            NetLog.add(u.host, "RTSP DESCRIBE $url → $st" + (if (st == 401) "  [offered: ${NetLog.describeChallenges(Http.splitChallenges(ch))}]" else ""), "RTSP $st")
            if (st == 401 && user.isNotEmpty()) {
                val h = Http.authHeader(ch, "DESCRIBE", url, user, pass)
                if (h != null) {
                    var r = runCatching { exchange(sock, "Authorization: $h\r\n", 2) }.getOrNull()
                    if (r == null || r.first == -1) {
                        // the camera closed the connection after the 401: new connection, new challenge
                        sock.close()
                        sock = open()
                        val c2 = exchange(sock, "", 3)
                        val h2 = if (c2.first == 401) Http.authHeader(c2.second, "DESCRIBE", url, user, pass) else null
                        r = if (h2 != null) exchange(sock, "Authorization: $h2\r\n", 4) else c2
                        NetLog.add(u.host, "RTSP: camera closed the connection after 401, retried on a new one")
                    }
                    st = r.first; body = r.third
                    NetLog.add(u.host, "RTSP DESCRIBE $url  (sent ${Http.lastAuthUsed}, same connection) → $st" +
                        (if (st == 401) "  [offered again: ${NetLog.describeChallenges(Http.splitChallenges(r.second))}]" else ""), "RTSP $st")
                } else NetLog.add(u.host, "RTSP: cannot answer the login request (${Http.lastAuthUsed})", "RTSP auth unsupported")
            }
            Describe(st, body)
        } catch (e: Exception) {
            NetLog.add(u.host, "RTSP DESCRIBE $url → ${e.javaClass.simpleName}: ${e.message}", "RTSP ${e.javaClass.simpleName}")
            Describe(-1, "")
        } finally {
            runCatching { sock?.close() }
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
