package com.mn.ipcamviewer.data

/**
 * Stream URL templates of common IP camera brands. The MAIN stream (highest resolution)
 * is always listed first. Placeholders: {host} {port} {ch} {ch0} {ch2} {hik}
 */
data class Brand(val key: String, val label: String, val port: Int, val paths: List<String>, val snapshot: String = "")

object Brands {
    val ALL = listOf(
        Brand("generic", "Generic / Other (RTSP)", 554, listOf("rtsp://{host}:{port}/")),
        Brand("onvif", "ONVIF (auto-detect best stream)", 554, emptyList()),
        Brand("hikvision", "Hikvision / HiLook / Annke / EZVIZ", 554, listOf(
            "rtsp://{host}:{port}/Streaming/Channels/{hik}",
            "rtsp://{host}:{port}/h264/ch{ch}/main/av_stream",
            "rtsp://{host}:{port}/ISAPI/Streaming/Channels/{hik}")),
        Brand("dahua", "Dahua / Amcrest / Lorex / IMOU", 554, listOf(
            "rtsp://{host}:{port}/cam/realmonitor?channel={ch}&subtype=0",
            "rtsp://{host}:{port}/live")),
        Brand("uniview", "Uniview (UNV)", 554, listOf(
            "rtsp://{host}:{port}/unicast/c{ch}/s0/live", "rtsp://{host}:{port}/media/video{ch}")),
        Brand("reolink", "Reolink", 554, listOf(
            "rtsp://{host}:{port}/Preview_{ch2}_main",
            "rtsp://{host}:{port}/h264Preview_{ch2}_main",
            "rtsp://{host}:{port}/h265Preview_{ch2}_main")),
        Brand("tapo", "TP-Link Tapo / VIGI", 554, listOf("rtsp://{host}:{port}/stream1")),
        Brand("axis", "Axis", 554, listOf("rtsp://{host}:{port}/axis-media/media.amp", "http://{host}/mjpg/video.mjpg")),
        Brand("hanwha", "Hanwha / Samsung Wisenet", 554, listOf(
            "rtsp://{host}:{port}/profile2/media.smp", "rtsp://{host}:{port}/profile1/media.smp")),
        Brand("vivotek", "Vivotek", 554, listOf("rtsp://{host}:{port}/live1s1.sdp")),
        Brand("foscam", "Foscam", 88, listOf("rtsp://{host}:{port}/videoMain")),
        // Xiongmai: the login goes in the address itself ({user} / {pass} are filled in from the camera)
        Brand("xmeye", "XMEye / iCSee / Xiongmai (NetSurveillance)", 554, XM_PATHS),
        Brand("yoosee", "Yoosee / V380 / Chinese ONVIF cams", 554, listOf(
            "rtsp://{host}:{port}/onvif1", "rtsp://{host}:{port}/live/ch00_0", "rtsp://{host}:{port}/11")),
        Brand("ipwebcam", "Android 'IP Webcam' app (HTTP)", 8080, listOf(
            "http://{host}:{port}/video", "rtsp://{host}:{port}/h264_ulaw.sdp")),
        Brand("mjpeg", "HTTP MJPEG (generic)", 80, listOf(
            "http://{host}:{port}/video", "http://{host}:{port}/mjpg/video.mjpg",
            "http://{host}:{port}/video.cgi", "http://{host}:{port}/videostream.cgi")),
        Brand("snapshot", "HTTP JPEG snapshot", 80, listOf(
            "http://{host}:{port}/snapshot.jpg", "http://{host}:{port}/image.jpg")),
    )

    /** Xiongmai (iCSee / XMEye) RTSP addresses: user and password inside the address, no Digest login */
    val XM_PATHS get() = listOf(
        "rtsp://{host}:{port}/user={user}&password={pass}&channel={ch}&stream=0.sdp?",
        "rtsp://{host}:{port}/user={user}_password={pass}_channel={ch}_stream=0.sdp?real_stream",
    )

    /** fills {user} / {pass} of Xiongmai addresses */
    fun withCreds(url: String, user: String, pass: String) = url.replace("{user}", user).replace("{pass}", pass)

    val COMMON_RTSP_PATHS = listOf(
        "/Streaming/Channels/{hik}", "/cam/realmonitor?channel={ch}&subtype=0", "/stream1", "/Preview_{ch2}_main",
        "/h264Preview_{ch2}_main", "/unicast/c{ch}/s0/live", "/live/ch00_0", "/onvif1", "/profile2/media.smp",
        "/axis-media/media.amp", "/live1s1.sdp", "/videoMain", "/h264/ch{ch}/main/av_stream", "/live/main",
        "/main", "/live", "/live.sdp", "/11", "/1", "/ch0_0.h264", "/stream0", "/",
    )

    fun byKey(key: String) = ALL.firstOrNull { it.key == key } ?: ALL[0]

    private fun fmt(t: String, host: String, port: Int, ch: Int): String {
        val c = ch.coerceAtLeast(1)
        return t.replace("{host}", host).replace("{port}", port.toString()).replace("{ch2}", "%02d".format(c))
            .replace("{ch0}", (c - 1).toString()).replace("{hik}", (c * 100 + 1).toString())
            .replace("{ch}", c.toString())
    }

    fun candidateUrls(brandKey: String, host: String, port: Int, channel: Int): List<String> {
        val b = byKey(brandKey)
        val p = if (port > 0) port else b.port
        val urls = if (b.key == "generic" || b.key == "onvif") COMMON_RTSP_PATHS.map { fmt("rtsp://{host}:{port}$it", host, p, channel) }
        else b.paths.map { fmt(it, host, p, channel) }
        return urls.distinct()
    }

    fun defaultUrl(brandKey: String, host: String, port: Int, channel: Int): String =
        candidateUrls(brandKey, host, port, channel).firstOrNull() ?: ""

    /**
     * The same stream URL for another channel of an NVR / DVR (Hikvision 101 -> 201, Dahua channel=1 -> 2...),
     * or null when the URL has no known channel part.
     */
    fun channelUrl(url: String, n: Int): String? {
        val rules = listOf<Pair<Regex, (MatchResult) -> String>>(
            Regex("(/Streaming/Channels/)(\\d+)(0[12])(?=\\b|\\?|$)", RegexOption.IGNORE_CASE) to { m -> m.groupValues[1] + n + m.groupValues[3] },
            Regex("([?&]channel=)\\d+") to { m -> m.groupValues[1] + n },
            Regex("(/h264/ch)\\d+(/)") to { m -> m.groupValues[1] + n + m.groupValues[2] },
            Regex("(/unicast/c)\\d+(/)") to { m -> m.groupValues[1] + n + m.groupValues[2] },
            Regex("(Preview_)\\d{2}(_)") to { m -> m.groupValues[1] + "%02d".format(n) + m.groupValues[2] },
        )
        for ((re, f) in rules) re.find(url)?.let { m -> return url.replaceRange(m.range, f(m)) }
        return null
    }

    /** Guess the sub (low resolution) stream URL from a main stream URL of a known brand. */
    fun guessSubUrl(main: String): String? {
        val rules = listOf(
            Regex("(/Streaming/Channels/\\d*?)01(\\b|\\?|$)", RegexOption.IGNORE_CASE) to "$102$2",
            Regex("subtype=0") to "subtype=1",
            Regex("_main(\\b|$)") to "_sub$1",
            Regex("/stream1(\\b|$)") to "/stream2$1",
            Regex("/unicast/c(\\d+)/s0/") to "/unicast/c$1/s1/",
            Regex("/live/ch00_0") to "/live/ch00_1",
            Regex("/h264/ch(\\d+)/main/") to "/h264/ch$1/sub/",
        )
        for ((re, rep) in rules) if (re.containsMatchIn(main)) return re.replaceFirst(main, rep)
        return null
    }
}
