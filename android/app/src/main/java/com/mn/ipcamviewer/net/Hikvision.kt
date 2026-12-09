package com.mn.ipcamviewer.net

import com.mn.ipcamviewer.net.OnvifClient.Companion.all
import com.mn.ipcamviewer.net.OnvifClient.Companion.first
import com.mn.ipcamviewer.net.OnvifClient.Companion.text
import org.w3c.dom.Element

/**
 * Hikvision's own HTTP protocol (ISAPI), used next to RTSP:
 * - checks the login in ONE request and tells why it fails: wrong password (and tries left), locked
 *   (and for how long) or camera not activated
 * - reads the model, the RTSP port and every channel with its real resolution (NVR / DVR included)
 */
object Hikvision {
    enum class Login { OK, WRONG, LOCKED, NOT_ACTIVATED, NOT_HIKVISION }

    data class Check(val login: Login, val unlockMinutes: Int = 0, val triesLeft: Int = -1, val port: Int = 80)

    data class Channel(val id: Int, val name: String, val width: Int, val height: Int, val codec: String)

    data class Info(val model: String, val name: String, val rtspPort: Int, val channels: List<Channel>)

    /** Is there a Hikvision ISAPI server on this port, and does it accept the login? */
    fun check(host: String, port: Int, user: String, pass: String): Check {
        val base = "http://$host:$port"
        val r = try { Http.request("$base/ISAPI/Security/userCheck", user, pass, timeoutMs = 4000) } catch (e: Exception) {
            return Check(Login.NOT_HIKVISION, port = port)
        }
        val body = r.body?.toString(Charsets.UTF_8) ?: ""
        if (!body.contains("userCheck") && !body.contains("ResponseStatus") && r.code != 401) return Check(Login.NOT_HIKVISION, port = port)
        val x = runCatching { OnvifClient.parse(r.body!!).documentElement }.getOrNull()
        val status = x?.text("statusValue")?.toIntOrNull() ?: r.code
        val activated = x?.text("isActivated")
        if (activated.equals("false", true)) return Check(Login.NOT_ACTIVATED, port = port)
        val lock = x?.text("lockStatus") ?: ""
        val unlock = x?.text("unlockTime")?.toIntOrNull() ?: 0
        val retry = x?.text("retryLoginTime")?.toIntOrNull() ?: -1
        NetLog.add(host, "ISAPI userCheck port $port → statusValue=$status statusString=${x?.text("statusString")} lockStatus=$lock unlockTime=$unlock retryLoginTime=$retry isActivated=$activated",
            "ISAPI $status" + if (lock.equals("lock", true)) " locked" else "")
        return when {
            lock.equals("lock", true) || (status == 401 && unlock > 0) -> Check(Login.LOCKED, (unlock + 59) / 60, port = port)
            status == 200 && r.code in 200..299 -> Check(Login.OK, port = port)
            status == 401 || r.code == 401 -> if (x == null && !looksHik(r)) Check(Login.NOT_HIKVISION, port = port) else Check(Login.WRONG, triesLeft = retry, port = port)
            else -> Check(Login.NOT_HIKVISION, port = port)
        }
    }

    private fun looksHik(r: Http.Result) = r.contentType.contains("xml")

    /** Model, RTSP port and channels; call only after a successful [check]. */
    fun info(host: String, port: Int, user: String, pass: String): Info {
        val base = "http://$host:$port"
        fun get(path: String): Element? = runCatching {
            val r = Http.request(base + path, user, pass, timeoutMs = 6000)
            if (r.code in 200..299) OnvifClient.parse(r.body!!).documentElement else null
        }.getOrNull()
        val dev = get("/ISAPI/System/deviceInfo")
        val model = dev?.text("model") ?: ""
        val name = dev?.text("deviceName") ?: ""
        var rtsp = 554
        get("/ISAPI/Security/adminAccesses")?.all("AdminAccessProtocol")?.forEach { p ->
            if (p.text("protocol").equals("RTSP", true)) p.text("portNo").toIntOrNull()?.let { rtsp = it }
        }
        // names of the cameras connected to an NVR
        val names = HashMap<Int, String>()
        get("/ISAPI/ContentMgmt/InputProxy/channels")?.all("InputProxyChannel")?.forEach { c ->
            val id = c.text("id").toIntOrNull() ?: return@forEach
            names[id] = c.text("name")
        }
        val channels = mutableListOf<Channel>()
        get("/ISAPI/Streaming/channels")?.all("StreamingChannel")?.forEach { s ->
            val id = s.text("id").toIntOrNull() ?: return@forEach
            if (s.text("enabled").equals("false", true)) return@forEach
            val v = s.first("Video")
            channels += Channel(
                id = id,
                name = names[id / 100] ?: s.text("channelName"),
                width = v?.text("videoResolutionWidth")?.toIntOrNull() ?: 0,
                height = v?.text("videoResolutionHeight")?.toIntOrNull() ?: 0,
                codec = v?.text("videoCodecType")?.uppercase()?.replace(".", "")?.replace("H265+", "H265")?.replace("H264+", "H264") ?: "",
            )
        }
        return Info(model, name, rtsp, channels)
    }

    /** channel id (101, 201 ...) in a Hikvision RTSP address, or null */
    fun channelId(url: String): Int? =
        Regex("(?i)/Streaming/(?:Channels|tracks)/(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull()

    fun pictureUrl(host: String, port: Int, id: Int) = "http://$host:$port/ISAPI/Streaming/channels/$id/picture"

    data class Report(val text: String, val encrypted: Boolean, val smartCodec: Boolean, val codec: String)

    /**
     * The channel's video settings, and every "encrypt" switch the device reports (Hik-Connect stream
     * encryption makes the video unreadable for every app except Hikvision's own).
     */
    fun streamReport(host: String, port: Int, user: String, pass: String, id: Int): Report {
        val base = "http://$host:$port"
        fun get(path: String): Element? = runCatching {
            val r = Http.request(base + path, user, pass, timeoutMs = 5000)
            if (r.code in 200..299) OnvifClient.parse(r.body!!).documentElement else null
        }.getOrNull()
        val sb = StringBuilder()
        var codec = ""
        var smart = false
        get("/ISAPI/Streaming/channels/$id")?.let { ch ->
            val v = ch.first("Video")
            codec = v?.text("videoCodecType") ?: ""
            smart = v?.first("SmartCodec")?.text("enabled").equals("true", true) || codec.contains("+")
            sb.append("ISAPI channel $id: codec=$codec smartCodec=$smart ")
            sb.append("${v?.text("videoResolutionWidth")}x${v?.text("videoResolutionHeight")} ")
            sb.append("fps=${v?.text("maxFrameRate")} bitrate=${v?.text("vbrUpperCap")?.ifEmpty { null } ?: v?.text("constantBitRate")} ")
            sb.append("GOP=${v?.text("GovLength")} profile=${v?.text("H264Profile")?.ifEmpty { null } ?: v?.text("H265Profile")}\n")
        }
        var encrypted = false
        for (path in listOf("/ISAPI/System/Network/EZVIZ", "/ISAPI/System/Network/Ezviz", "/ISAPI/Streaming/encryption")) {
            val x = get(path) ?: continue
            walk(x) { name, value ->
                if (name.contains("ncrypt", true)) {
                    sb.append("$path: $name=$value\n")
                    if (value.equals("true", true)) encrypted = true
                }
            }
        }
        get("/ISAPI/System/workingstatus")?.all("ChanStatus")?.firstOrNull { it.text("chanNo").toIntOrNull() == id / 100 }?.let { c ->
            val fields = mutableListOf<String>()
            var n = c.firstChild
            while (n != null) { if (n is Element && n.firstChild?.nextSibling == null) fields += "${n.localName ?: n.nodeName}=${n.textContent.trim()}"; n = n.nextSibling }
            sb.append("working status: ${fields.joinToString(" ")}\n")
        }
        return Report(sb.toString().trim(), encrypted, smart, codec)
    }

    private fun walk(e: Element, f: (String, String) -> Unit) {
        var n = e.firstChild
        var leaf = true
        while (n != null) {
            if (n is Element) { leaf = false; walk(n, f) }
            n = n.nextSibling
        }
        if (leaf) f(e.localName ?: e.nodeName, e.textContent.trim())
    }

    /**
     * Sets the channel to plain H.264 and turns off H.264+/H.265+ (Smart Codec): the format every phone
     * decodes. Returns null when the device accepted it, else the device's answer.
     */
    fun setPlainH264(host: String, port: Int, user: String, pass: String, id: Int): String? {
        val url = "http://$host:$port/ISAPI/Streaming/channels/$id"
        val r = Http.request(url, user, pass, timeoutMs = 6000)
        if (r.code !in 200..299 || r.body == null) return "HTTP ${r.code}"
        var xml = r.body.toString(Charsets.UTF_8)
        xml = xml.replace(Regex("<videoCodecType>[^<]*</videoCodecType>"), "<videoCodecType>H.264</videoCodecType>")
        xml = xml.replace(Regex("(<SmartCodec[^>]*>\\s*<enabled>)true(</enabled>)"), "$1false$2")
        val put = Http.request(url, user, pass, method = "PUT", body = xml.toByteArray(), contentType = "application/xml", timeoutMs = 10000)
        val answer = put.body?.toString(Charsets.UTF_8) ?: ""
        val status = Regex("<statusCode>(\\d+)</statusCode>").find(answer)?.groupValues?.get(1)?.toIntOrNull()
        return if (put.code in 200..299 && (status == null || status == 1 || status == 7)) null
        else Regex("<subStatusCode>([^<]*)</subStatusCode>").find(answer)?.groupValues?.get(1) ?: "HTTP ${put.code}"
    }
}
