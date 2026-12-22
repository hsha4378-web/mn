package com.mn.kurdcast.common

/**
 * DIAL, the open protocol smart TVs use to show up under the Cast button of the YouTube app:
 * the phone asks the network over SSDP, reads the TV's description, then POSTs to /apps/YouTube
 * with a pairing code, which YouTube's own TV page takes from its address. Pure text: unit tested.
 */
object Dial {
    const val GROUP = "239.255.255.250"
    const val PORT = 1900
    const val ST = "urn:dial-multiscreen-org:service:dial:1"
    const val APP = "YouTube"
    const val MAX_PAYLOAD = 4096

    /** The answers to one search packet (empty when it is not for us). */
    fun searchReplies(packet: String, base: String, uuid: String): List<String> {
        val lines = packet.split("\r\n", "\n")
        if (!lines.first().startsWith("M-SEARCH", true)) return emptyList()
        val head = lines.drop(1).filter { it.contains(':') }.associate { it.substringBefore(':').trim().uppercase() to it.substringAfter(':').trim() }
        if (head["MAN"]?.contains("ssdp:discover") != true) return emptyList()
        val targets = when (head["ST"]) {
            ST -> listOf(ST)
            "ssdp:all" -> listOf("upnp:rootdevice", ST)
            "upnp:rootdevice" -> listOf("upnp:rootdevice")
            "uuid:$uuid" -> listOf("uuid:$uuid")
            else -> emptyList()
        }
        return targets.map { st ->
            "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nEXT: \r\nLOCATION: $base/dial/dd.xml\r\n" +
                "SERVER: Linux/4.9 UPnP/1.1 KurdCast/2.0\r\nBOOTID.UPNP.ORG: 1\r\nCONFIGID.UPNP.ORG: 1\r\nST: $st\r\nUSN: ${usn(uuid, st)}\r\n\r\n"
        }
    }

    private fun usn(uuid: String, st: String) = if (st.startsWith("uuid:")) st else "uuid:$uuid::$st"

    /** "I am here", sent when the server starts or the address changes. */
    fun alive(base: String, uuid: String): String =
        "NOTIFY * HTTP/1.1\r\nHOST: $GROUP:$PORT\r\nCACHE-CONTROL: max-age=1800\r\nLOCATION: $base/dial/dd.xml\r\nNT: $ST\r\n" +
            "NTS: ssdp:alive\r\nSERVER: Linux/4.9 UPnP/1.1 KurdCast/2.0\r\nUSN: ${usn(uuid, ST)}\r\n\r\n"

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun description(name: String, maker: String, model: String, uuid: String): String =
        """<?xml version="1.0"?>
<root xmlns="urn:schemas-upnp-org:device-1-0">
<specVersion><major>1</major><minor>0</minor></specVersion>
<device>
<deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType>
<friendlyName>${esc(name)}</friendlyName>
<manufacturer>${esc(maker)}</manufacturer>
<modelName>${esc(model)}</modelName>
<UDN>uuid:$uuid</UDN>
<serviceList><service>
<serviceType>$ST</serviceType>
<serviceId>urn:dial-multiscreen-org:serviceId:dial</serviceId>
<controlURL>/dial/none</controlURL><eventSubURL>/dial/none</eventSubURL><SCPDURL>/dial/none</SCPDURL>
</service></serviceList>
</device>
</root>
"""

    fun appInfo(running: Boolean, data: Map<String, String>): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<service xmlns=\"urn:dial-multiscreen-org:schemas:dial\" dialVer=\"2.1\">\n" +
            "<name>$APP</name>\n<options allowStop=\"true\"/>\n<state>${if (running) "running" else "stopped"}</state>\n" +
            (if (running) "<link rel=\"run\" href=\"run\"/>\n" else "") +
            "<additionalData>" + data.entries.filter { tag.matches(it.key) }.joinToString("") { "<${it.key}>${esc(it.value)}</${it.key}>" } +
            "</additionalData>\n</service>\n"

    private val tag = Regex("[A-Za-z_][A-Za-z0-9_-]{0,40}")

    /** The start parameters go into the address of YouTube's page, so only query characters are accepted. */
    fun validPayload(p: String) = p.length <= MAX_PAYLOAD && p.all { it.isLetterOrDigit() && it.code < 128 || it in "-._~%&=+!*'(),:;/@$?" }

    fun launchUrl(payload: String, port: Int): String =
        YouTube.TV + "?" + (if (payload.isBlank()) "" else payload.trim('&', '?') + "&") +
            "additionalDataUrl=" + java.net.URLEncoder.encode("http://localhost:$port/apps/$APP/dial_data?", "UTF-8")

    fun form(body: String): Map<String, String> = body.split('&').filter { it.contains('=') }.take(20).associate {
        fun d(s: String) = try { java.net.URLDecoder.decode(s, "UTF-8") } catch (e: Exception) { s }
        d(it.substringBefore('=')) to d(it.substringAfter('='))
    }

    /** Web pages of other sites must not start apps on the TV (DIAL 2.1, section 6.6). Apps send no Origin or "package:". */
    fun originAllowed(origin: String?): Boolean {
        if (origin.isNullOrBlank() || origin.startsWith("package:")) return true
        return origin.startsWith("https://") && YouTube.isYouTube(origin)
    }
}
