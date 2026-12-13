package com.mn.ipcamviewer.net

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.mn.ipcamviewer.data.Camera
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/**
 * Talk through the camera's speaker (Hikvision ISAPI two-way audio): the phone's microphone is sent as
 * G.711 (8 kHz). [start] blocks until the camera accepts the sound or refuses; call it on a background thread.
 */
class TwoWayAudio(private val cam: Camera) {
    @Volatile private var running = false
    private var socket: Socket? = null
    private var record: AudioRecord? = null
    private var channel = "1"
    private var port = 80
    private var host = ""
    var codec = ""
        private set

    fun supported() = Hikvision.channelId(cam.url) != null || cam.brand == "hikvision"

    private fun get(path: String) = Http.request("http://$host:$port$path", cam.username, cam.password, timeoutMs = 6000)
    private fun put(path: String, body: String? = null) = Http.request("http://$host:$port$path", cam.username, cam.password, "PUT",
        body?.toByteArray() ?: ByteArray(0), "application/xml", timeoutMs = 6000)

    /** Opens the camera's audio and the microphone; throws with a readable reason. */
    @SuppressLint("MissingPermission")
    fun start() {
        val c = Endpoint.effective(cam)
        host = c.host.ifBlank { runCatching { URI(c.url.trim()).host }.getOrNull() ?: "" }
        var found: Http.Result? = null
        for (p in listOf(c.onvifPort, 80).filter { it > 0 && it != 8899 && it != 2020 && it != 8000 }.distinct()) {
            port = p
            val r = runCatching { get("/ISAPI/System/TwoWayAudio/channels") }.getOrNull() ?: continue
            if (r.code == 401) throw Exception("HTTP 401 (user / password)")
            if (r.code in 200..299) { found = r; break }
        }
        val list = found ?: throw Exception("this device has no two-way audio (ISAPI)")
        val xml = String(list.body ?: ByteArray(0))
        // the camera's own channel number for the stream's channel, else the first one
        val ids = Regex("<id>(\\d+)</id>").findAll(xml).map { it.groupValues[1] }.toList()
        val want = ((Hikvision.channelId(c.url) ?: 101) / 100).toString()
        channel = if (want in ids) want else ids.firstOrNull() ?: "1"
        var cfg = String(get("/ISAPI/System/TwoWayAudio/channels/$channel").body ?: ByteArray(0))
        codec = Regex("<audioCompressionType>([^<]+)</audioCompressionType>").find(cfg)?.groupValues?.get(1) ?: "G.711ulaw"
        if (!codec.startsWith("G.711")) {
            // only G.711 is sent: ask the camera to switch
            cfg = cfg.replace(Regex("<audioCompressionType>[^<]+</audioCompressionType>"), "<audioCompressionType>G.711ulaw</audioCompressionType>")
            val r = put("/ISAPI/System/TwoWayAudio/channels/$channel", cfg)
            if (r.code !in 200..299) throw Exception("the camera uses $codec; G.711 could not be set (HTTP ${r.code})")
            codec = "G.711ulaw"
        }
        val open = put("/ISAPI/System/TwoWayAudio/channels/$channel/open")
        if (open.code == 401) throw Exception("HTTP 401 (user / password)")
        if (open.code !in 200..299) throw Exception("open: HTTP ${open.code} " + statusText(open))
        val session = Regex("<sessionId>([^<]+)</sessionId>").find(String(open.body ?: ByteArray(0)))?.groupValues?.get(1)
        val path = "/ISAPI/System/TwoWayAudio/channels/$channel/audioData" + (session?.let { "?sessionId=$it" } ?: "")
        val s = openData(path)
        socket = s
        val rate = 8000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200))
        if (rec.state != AudioRecord.STATE_INITIALIZED) { stop(); throw Exception("microphone not available") }
        record = rec
        running = true
        val alaw = codec.contains("alaw", true)
        Thread {
            val pcm = ShortArray(160) // 20 ms
            val out = ByteArray(160)
            try {
                rec.startRecording()
                val os = s.getOutputStream()
                while (running) {
                    val n = rec.read(pcm, 0, pcm.size)
                    if (n <= 0) continue
                    for (i in 0 until n) out[i] = if (alaw) G711.alaw(pcm[i]) else G711.ulaw(pcm[i])
                    os.write(out, 0, n)
                }
            } catch (_: Exception) {
            } finally { runCatching { rec.stop() } }
        }.apply { name = "talk"; start() }
    }

    /** PUT audioData with an empty body, then the sound is written on the same connection (as the camera's own apps do) */
    private fun openData(path: String): Socket {
        fun request(auth: String?) = buildString {
            append("PUT $path HTTP/1.1\r\nHost: $host:$port\r\nContent-Type: application/octet-stream\r\n")
            append("Content-Length: 0\r\nConnection: keep-alive\r\n")
            auth?.let { append("Authorization: $it\r\n") }
            append("\r\n")
        }
        var s = Socket().apply { connect(InetSocketAddress(host, port), 6000); soTimeout = 6000 }
        s.getOutputStream().write(request(null).toByteArray())
        var resp = readResponse(s.getInputStream())
        if (resp.code == 401) {
            val auth = Http.authHeader(resp.challenges, "PUT", path, cam.username, cam.password) ?: throw Exception("HTTP 401")
            if (resp.closed) { s.close(); s = Socket().apply { connect(InetSocketAddress(host, port), 6000); soTimeout = 6000 } }
            s.getOutputStream().write(request(auth).toByteArray())
            resp = readResponse(s.getInputStream())
        }
        if (resp.code !in 200..299) { s.close(); throw Exception("audioData: HTTP ${resp.code}") }
        s.soTimeout = 0
        return s
    }

    private class Resp(val code: Int, val challenges: List<String>, val closed: Boolean)

    private fun readResponse(ins: InputStream): Resp {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val b = ins.read()
            if (b < 0) break
            head.append(b.toChar())
            if (head.length > 16000) break
        }
        val lines = head.lines()
        val code = lines.firstOrNull()?.split(' ')?.getOrNull(1)?.toIntOrNull() ?: 0
        val headers = lines.drop(1).mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim().lowercase() to l.substring(it + 1).trim() } }
        val len = headers.firstOrNull { it.first == "content-length" }?.second?.toIntOrNull() ?: 0
        var left = len
        val buf = ByteArray(1024)
        while (left > 0) { val n = ins.read(buf, 0, minOf(buf.size, left)); if (n < 0) break; left -= n }
        val closed = headers.any { it.first == "connection" && it.second.equals("close", true) }
        return Resp(code, headers.filter { it.first == "www-authenticate" }.map { it.second }, closed)
    }

    private fun statusText(r: Http.Result) =
        Regex("<subStatusCode>([^<]+)</subStatusCode>").find(String(r.body ?: ByteArray(0)))?.groupValues?.get(1) ?: ""

    fun stop() {
        running = false
        runCatching { record?.release() }
        record = null
        runCatching { socket?.close() }
        socket = null
        if (host.isNotEmpty()) runCatching { put("/ISAPI/System/TwoWayAudio/channels/$channel/close") }
    }
}

/** G.711 encoders (ITU-T), 16-bit PCM → 8-bit */
object G711 {
    fun ulaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s < 0) { s = -s; 0x80 } else 0
        if (s > 32635) s = 32635
        s += 0x84
        var exp = 7
        var mask = 0x4000
        while (exp > 0 && (s and mask) == 0) { exp--; mask = mask shr 1 }
        val mant = (s shr (exp + 3)) and 0x0F
        return (sign or (exp shl 4) or mant).inv().toByte()
    }

    fun alaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s >= 0) 0x80 else { s = -s - 1; 0 }
        if (s > 32767) s = 32767
        val out = if (s >= 256) {
            var exp = 7
            var mask = 0x4000
            while (exp > 1 && (s and mask) == 0) { exp--; mask = mask shr 1 }
            (exp shl 4) or ((s shr (exp + 3)) and 0x0F)
        } else s shr 4
        return ((out or sign) xor 0x55).toByte()
    }
}
