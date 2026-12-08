package com.mn.ipcamviewer.net

import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

class OnvifException(msg: String) : Exception(msg)

data class OnvifProfile(
    val token: String, val name: String, val encoding: String, val width: Int, val height: Int,
    val fps: Float, val bitrate: Int, val hasPtz: Boolean, val encoderToken: String = "",
    /** video source = camera input; an NVR / DVR has one per channel */
    val sourceToken: String = "",
)

/** What the camera's encoder can do (from GetVideoEncoderConfigurationOptions). */
data class EncoderOptions(val resolutions: List<Pair<Int, Int>>, val maxFps: Int, val maxBitrate: Int) {
    val best get() = resolutions.maxByOrNull { it.first * it.second }
}

/** Result of raising a profile to the camera's maximum quality. */
data class QualityChange(val oldW: Int, val oldH: Int, val newW: Int, val newH: Int, val oldBitrate: Int, val newBitrate: Int) {
    val changed get() = oldW != newW || oldH != newH || oldBitrate != newBitrate
}

data class DiscoveredDevice(
    val ip: String, val port: Int, val xaddr: String = "", val name: String = "", val hardware: String = "",
    val onvif: Boolean = true, val ports: List<Int> = emptyList(), val brandHint: String = "",
)

/** Minimal ONVIF client: device info, profiles, highest-quality stream URI, PTZ. */
class OnvifClient(
    private val host: String, port: Int, private val user: String, private val pass: String, xaddr: String = "",
) {
    val deviceUrl: String = xaddr.ifEmpty { "http://$host:${if (port > 0) port else 80}/onvif/device_service" }
    var mediaUrl = ""
        private set
    var ptzUrl = ""
        private set
    private var offsetMs = 0L

    companion object {
        const val SCHEMA = "http://www.onvif.org/ver10/schema"
        const val DEVICE = "http://www.onvif.org/ver10/device/wsdl"
        const val MEDIA = "http://www.onvif.org/ver10/media/wsdl"
        const val PTZ = "http://www.onvif.org/ver20/ptz/wsdl"

        fun parse(bytes: ByteArray): Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(ByteArrayInputStream(bytes))

        fun Element.all(name: String): List<Element> {
            val nl = getElementsByTagNameNS("*", name)
            return (0 until nl.length).map { nl.item(it) as Element }
        }

        fun Element.first(name: String): Element? = all(name).firstOrNull()
        fun Element.text(name: String): String = first(name)?.textContent?.trim() ?: ""
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }

    private fun header(): String {
        if (user.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val created = fmt.format(Date(System.currentTimeMillis() + offsetMs))
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val digest = MessageDigest.getInstance("SHA-1").digest(nonce + created.toByteArray() + pass.toByteArray())
        val b64 = Base64.getEncoder()
        return "<s:Header><Security s:mustUnderstand=\"1\" xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd\">" +
            "<UsernameToken><Username>${esc(user)}</Username>" +
            "<Password Type=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest\">${b64.encodeToString(digest)}</Password>" +
            "<Nonce EncodingType=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary\">${b64.encodeToString(nonce)}</Nonce>" +
            "<Created xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd\">$created</Created>" +
            "</UsernameToken></Security></s:Header>"
    }

    private fun call(url: String, body: String, auth: Boolean = true): Element {
        val env = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><s:Envelope xmlns:s=\"http://www.w3.org/2003/05/soap-envelope\">" +
            (if (auth) header() else "") + "<s:Body>$body</s:Body></s:Envelope>"
        val r = try {
            Http.request(url, if (auth) user else "", pass, "POST", env.toByteArray(), "application/soap+xml; charset=utf-8")
        } catch (e: Exception) {
            throw OnvifException("connection failed: ${e.javaClass.simpleName}")
        }
        val root = try {
            parse(r.body ?: ByteArray(0)).documentElement
        } catch (e: Exception) {
            throw OnvifException("HTTP ${r.code}: invalid response")
        }
        root.first("Fault")?.let { f ->
            val reason = f.text("Text").ifEmpty { f.text("faultstring") }.ifEmpty { "SOAP fault" }
            if (r.code == 401 || reason.contains("auth", true) || f.textContent.contains("NotAuthorized"))
                throw OnvifException("authentication failed")
            throw OnvifException(reason)
        }
        if (r.code >= 400) throw OnvifException("HTTP ${r.code}")
        return root
    }

    /** Cameras behind NAT often report an internal address: keep the host the user typed. */
    private fun fixHost(url: String): String = try {
        val u = URI(url)
        if (u.host != null && u.host != host) URI(u.scheme, u.userInfo, host, u.port, u.path, u.query, u.fragment).toString() else url
    } catch (e: Exception) {
        url
    }

    /** Sync clock, read capabilities and device information. */
    fun connect(): Map<String, String> {
        try {
            val utc = call(deviceUrl, "<GetSystemDateAndTime xmlns=\"$DEVICE\"/>", auth = false).first("UTCDateTime")
            if (utc != null) {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(utc.text("Year").toInt(), utc.text("Month").toInt() - 1, utc.text("Day").toInt(),
                        utc.text("Hour").toInt(), utc.text("Minute").toInt(), utc.text("Second").toInt())
                }
                offsetMs = cal.timeInMillis - System.currentTimeMillis()
            }
        } catch (_: Exception) {
        }
        val caps = call(deviceUrl, "<GetCapabilities xmlns=\"$DEVICE\"><Category>All</Category></GetCapabilities>")
        caps.all("Media").map { it.text("XAddr") }.firstOrNull { it.isNotEmpty() }?.let { mediaUrl = fixHost(it) }
        caps.all("PTZ").map { it.text("XAddr") }.firstOrNull { it.isNotEmpty() }?.let { ptzUrl = fixHost(it) }
        if (mediaUrl.isEmpty()) mediaUrl = deviceUrl
        val info = call(deviceUrl, "<GetDeviceInformation xmlns=\"$DEVICE\"/>")
        return listOf("Manufacturer", "Model", "FirmwareVersion", "SerialNumber").associateWith { info.text(it) }
    }

    fun profiles(): List<OnvifProfile> = call(mediaUrl, "<GetProfiles xmlns=\"$MEDIA\"/>").all("Profiles").map { p ->
        val vec = p.first("VideoEncoderConfiguration")
        val res = vec?.first("Resolution")
        val rc = vec?.first("RateControl")
        OnvifProfile(
            token = p.getAttribute("token"),
            name = p.text("Name"),
            encoding = vec?.text("Encoding") ?: "",
            width = res?.text("Width")?.toIntOrNull() ?: 0,
            height = res?.text("Height")?.toIntOrNull() ?: 0,
            fps = rc?.text("FrameRateLimit")?.toFloatOrNull() ?: 0f,
            bitrate = rc?.text("BitrateLimit")?.toFloatOrNull()?.toInt() ?: 0,
            hasPtz = p.first("PTZConfiguration") != null,
            encoderToken = vec?.getAttribute("token") ?: "",
            sourceToken = p.first("VideoSourceConfiguration")?.text("SourceToken") ?: "",
        )
    }

    /** Resolutions / fps / bitrate the camera supports for this encoder configuration. */
    fun encoderOptions(encoderToken: String, profileToken: String, encoding: String): EncoderOptions {
        val root = call(mediaUrl, "<GetVideoEncoderConfigurationOptions xmlns=\"$MEDIA\">" +
            "<ConfigurationToken>${esc(encoderToken)}</ConfigurationToken><ProfileToken>${esc(profileToken)}</ProfileToken>" +
            "</GetVideoEncoderConfigurationOptions>")
        // prefer the section of the current codec (<H264>, <H265>, <JPEG>...), else take all
        val enc = encoding.uppercase().replace("HEVC", "H265")
        val section = root.all(enc).firstOrNull { it.all("ResolutionsAvailable").isNotEmpty() } ?: root
        val res = section.all("ResolutionsAvailable").mapNotNull { r ->
            val w = r.text("Width").toIntOrNull() ?: return@mapNotNull null
            val h = r.text("Height").toIntOrNull() ?: return@mapNotNull null
            w to h
        }.distinct()
        val fps = section.all("FrameRateRange").mapNotNull { it.text("Max").toIntOrNull() }.maxOrNull() ?: 0
        val br = (section.all("BitrateRange") + root.all("BitrateRange")).mapNotNull { it.text("Max").toIntOrNull() }.maxOrNull() ?: 0
        return EncoderOptions(res, fps, br)
    }

    /**
     * Sets the profile's encoder to the highest resolution the camera supports and raises the bitrate
     * (never lowers anything). Saved permanently in the camera.
     */
    fun raiseToMaxQuality(profile: OnvifProfile): QualityChange {
        val opts = encoderOptions(profile.encoderToken, profile.token, profile.encoding)
        val best = opts.best ?: throw OnvifException("camera did not report its resolutions")
        val cfg = call(mediaUrl, "<GetVideoEncoderConfiguration xmlns=\"$MEDIA\">" +
            "<ConfigurationToken>${esc(profile.encoderToken)}</ConfigurationToken></GetVideoEncoderConfiguration>")
            .first("Configuration") ?: throw OnvifException("no encoder configuration")
        val res = cfg.first("Resolution") ?: throw OnvifException("no resolution in configuration")
        val oldW = res.text("Width").toIntOrNull() ?: 0
        val oldH = res.text("Height").toIntOrNull() ?: 0
        val newW: Int
        val newH: Int
        if (best.first * best.second > oldW * oldH) { newW = best.first; newH = best.second } else { newW = oldW; newH = oldH }
        res.first("Width")?.textContent = newW.toString()
        res.first("Height")?.textContent = newH.toString()
        // bitrate: enough for the resolution (kbps), never above the camera's limit, never lower than before
        val rc = cfg.first("RateControl")
        val oldBr = rc?.text("BitrateLimit")?.toFloatOrNull()?.toInt() ?: 0
        val h265 = profile.encoding.uppercase().let { it.contains("265") || it.contains("HEVC") }
        val wanted = (newW.toLong() * newH / 1_000_000.0 * (if (h265) 1000 else 1800)).toInt()
        var newBr = maxOf(oldBr, wanted)
        if (opts.maxBitrate > 0) newBr = minOf(newBr, maxOf(opts.maxBitrate, oldBr))
        if (rc != null && oldBr > 0) rc.first("BitrateLimit")?.textContent = newBr.toString() else newBr = oldBr
        val change = QualityChange(oldW, oldH, newW, newH, oldBr, newBr)
        if (!change.changed) return change
        call(mediaUrl, "<SetVideoEncoderConfiguration xmlns=\"$MEDIA\">" + serialize(cfg) +
            "<ForcePersistence>true</ForcePersistence></SetVideoEncoderConfiguration>")
        return change
    }

    /** Element back to XML with explicit namespaces on every element (prefix-independent, works on any parser). */
    private fun serialize(el: Element): String = buildString {
        fun write(e: Element) {
            val name = e.localName ?: e.nodeName.substringAfter(':')
            append('<').append(name)
            e.namespaceURI?.let { append(" xmlns=\"").append(esc(it)).append('"') }
            val attrs = e.attributes
            for (i in 0 until attrs.length) {
                val a = attrs.item(i)
                if (a.nodeName.startsWith("xmlns")) continue
                if (a.namespaceURI != null) continue // skip foreign-namespace attributes
                append(' ').append(a.localName ?: a.nodeName).append("=\"").append(esc(a.nodeValue)).append('"')
            }
            append('>')
            val kids = e.childNodes
            for (i in 0 until kids.length) {
                val k = kids.item(i)
                when (k.nodeType) {
                    org.w3c.dom.Node.ELEMENT_NODE -> write(k as Element)
                    org.w3c.dom.Node.TEXT_NODE, org.w3c.dom.Node.CDATA_SECTION_NODE -> append(esc(k.nodeValue))
                }
            }
            append("</").append(name).append('>')
        }
        write(el)
    }

    fun streamUri(token: String): String = fixHost(call(mediaUrl,
        "<GetStreamUri xmlns=\"$MEDIA\"><StreamSetup><Stream xmlns=\"$SCHEMA\">RTP-Unicast</Stream>" +
            "<Transport xmlns=\"$SCHEMA\"><Protocol>RTSP</Protocol></Transport></StreamSetup>" +
            "<ProfileToken>${esc(token)}</ProfileToken></GetStreamUri>").text("Uri"))

    fun snapshotUri(token: String): String = fixHost(call(mediaUrl,
        "<GetSnapshotUri xmlns=\"$MEDIA\"><ProfileToken>${esc(token)}</ProfileToken></GetSnapshotUri>").text("Uri"))

    /** All profiles sorted best first (resolution, fps, bitrate). */
    fun sortedProfiles(): List<OnvifProfile> = profiles().filter { it.token.isNotEmpty() }
        .sortedWith(compareByDescending<OnvifProfile> { it.width * it.height }.thenByDescending { it.fps }.thenByDescending { it.bitrate })

    fun continuousMove(token: String, x: Float, y: Float, zoom: Float) {
        val sb = StringBuilder()
        if (x != 0f || y != 0f) sb.append("<PanTilt xmlns=\"$SCHEMA\" x=\"%.2f\" y=\"%.2f\"/>".format(Locale.US, x, y))
        if (zoom != 0f) sb.append("<Zoom xmlns=\"$SCHEMA\" x=\"%.2f\"/>".format(Locale.US, zoom))
        call(ptzUrl.ifEmpty { deviceUrl }, "<ContinuousMove xmlns=\"$PTZ\"><ProfileToken>${esc(token)}</ProfileToken><Velocity>$sb</Velocity></ContinuousMove>")
    }

    fun stop(token: String) {
        call(ptzUrl.ifEmpty { deviceUrl }, "<Stop xmlns=\"$PTZ\"><ProfileToken>${esc(token)}</ProfileToken><PanTilt>true</PanTilt><Zoom>true</Zoom></Stop>")
    }

    fun gotoHome(token: String) {
        call(ptzUrl.ifEmpty { deviceUrl }, "<GotoHomePosition xmlns=\"$PTZ\"><ProfileToken>${esc(token)}</ProfileToken></GotoHomePosition>")
    }
}

object OnvifDiscovery {
    /** WS-Discovery probe. The caller must hold a WifiManager.MulticastLock. */
    fun discover(timeoutMs: Long = 3000): List<DiscoveredDevice> {
        val probes = listOf("<d:Types xmlns:dn=\"http://www.onvif.org/ver10/network/wsdl\">dn:NetworkVideoTransmitter</d:Types>", "").map { types ->
            ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><e:Envelope xmlns:e=\"http://www.w3.org/2003/05/soap-envelope\" " +
                "xmlns:w=\"http://schemas.xmlsoap.org/ws/2004/08/addressing\" xmlns:d=\"http://schemas.xmlsoap.org/ws/2005/04/discovery\">" +
                "<e:Header><w:MessageID>uuid:${UUID.randomUUID()}</w:MessageID><w:To e:mustUnderstand=\"true\">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>" +
                "<w:Action e:mustUnderstand=\"true\">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header>" +
                "<e:Body><d:Probe>$types</d:Probe></e:Body></e:Envelope>").toByteArray()
        }
        val found = LinkedHashMap<String, DiscoveredDevice>()
        DatagramSocket(null).use { s ->
            s.reuseAddress = true
            s.bind(InetSocketAddress(0))
            s.soTimeout = 250
            val group = InetAddress.getByName("239.255.255.250")
            probes.forEach { s.send(DatagramPacket(it, it.size, group, 3702)) }
            val end = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(65535)
            while (System.currentTimeMillis() < end) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    s.receive(pkt)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val ip = pkt.address.hostAddress ?: continue
                val root = try {
                    OnvifClient.parse(pkt.data.copyOf(pkt.length)).documentElement
                } catch (_: Exception) {
                    continue
                }
                with(OnvifClient) {
                    val xaddrs = root.text("XAddrs").split(Regex("\\s+")).filter { it.isNotEmpty() }
                    if (xaddrs.isEmpty()) return@with
                    val xaddr = xaddrs.firstOrNull { runCatching { URI(it).host == ip }.getOrDefault(false) } ?: xaddrs[0]
                    var name = ""
                    var hw = ""
                    root.text("Scopes").split(Regex("\\s+")).forEach { sc ->
                        if ("/name/" in sc) name = URLDecoder.decode(sc.substringAfter("/name/"), "UTF-8")
                        if ("/hardware/" in sc) hw = URLDecoder.decode(sc.substringAfter("/hardware/"), "UTF-8")
                    }
                    val port = runCatching { URI(xaddr).port }.getOrDefault(80).let { if (it > 0) it else 80 }
                    found[ip] = DiscoveredDevice(ip, port, xaddr, name, hw, onvif = true)
                }
            }
        }
        return found.values.toList()
    }
}
