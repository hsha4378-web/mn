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
}
