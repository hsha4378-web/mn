package com.mn.ipcamviewer.data

import org.json.JSONObject
import java.util.UUID

data class Camera(
    var id: String = UUID.randomUUID().toString().take(12),
    var name: String = "Camera",
    var url: String = "",
    /** smaller stream used for the grid tiles (empty = use url) */
    var subUrl: String = "",
    var username: String = "",
    var password: String = "",
    var brand: String = "generic",
    var host: String = "",
    var port: Int = 0,
    var channel: Int = 1,
    var onvifPort: Int = 80,
    var onvifXaddr: String = "",
    var ptzProfile: String = "",
    /** "tcp" = no packet loss = best quality, "udp" = lowest latency */
    var transport: String = "tcp",
    var hwDecoding: Boolean = true,
    var motionEnabled: Boolean = false,
    var motionSensitivity: Int = 50,
    var recordOnMotion: Boolean = false,
    /** some cameras pan/tilt the wrong way: reverse left/right or up/down */
    var ptzInvertX: Boolean = false,
    var ptzInvertY: Boolean = false,
    /** AI: find people and vehicles, read number plates */
    var aiEnabled: Boolean = false,
    /** group shown as a tab ("" = automatic: one group per IP address) */
    var group: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("url", url); put("subUrl", subUrl); put("username", username)
        put("password", password); put("brand", brand); put("host", host); put("port", port)
        put("channel", channel); put("onvifPort", onvifPort); put("onvifXaddr", onvifXaddr)
        put("ptzProfile", ptzProfile); put("transport", transport); put("hwDecoding", hwDecoding)
        put("motionEnabled", motionEnabled); put("motionSensitivity", motionSensitivity)
        put("recordOnMotion", recordOnMotion)
        put("ptzInvertX", ptzInvertX); put("ptzInvertY", ptzInvertY)
        put("aiEnabled", aiEnabled)
        put("group", group)
    }

    companion object {
        fun fromJson(o: JSONObject) = Camera(
            id = o.optString("id", UUID.randomUUID().toString().take(12)),
            name = o.optString("name", "Camera"),
            url = o.optString("url"),
            subUrl = o.optString("subUrl"),
            username = com.mn.ipcamviewer.net.Creds.clean(o.optString("username")),
            password = com.mn.ipcamviewer.net.Creds.clean(o.optString("password")),
            brand = o.optString("brand", "generic"),
            host = o.optString("host"),
            port = o.optInt("port", 0),
            channel = o.optInt("channel", 1),
            onvifPort = o.optInt("onvifPort", 80),
            onvifXaddr = o.optString("onvifXaddr"),
            ptzProfile = o.optString("ptzProfile"),
            transport = o.optString("transport", "tcp"),
            hwDecoding = o.optBoolean("hwDecoding", true),
            motionEnabled = o.optBoolean("motionEnabled", false),
            motionSensitivity = o.optInt("motionSensitivity", 50),
            recordOnMotion = o.optBoolean("recordOnMotion", false),
            ptzInvertX = o.optBoolean("ptzInvertX", false),
            ptzInvertY = o.optBoolean("ptzInvertY", false),
            aiEnabled = o.optBoolean("aiEnabled", false),
            group = o.optString("group"),
        )
    }
}
