package com.mn.ipcamviewer.net

import com.mn.ipcamviewer.data.Brands
import com.mn.ipcamviewer.data.Camera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class FindResult(
    val streams: List<StreamInfo>,
    /** smaller stream for grid tiles ("" = none found) */
    val subUrl: String,
    val device: Map<String, String>?,
    val ptzProfile: String,
    val onvifXaddr: String,
    /** the camera's RTSP / HTTP server refused the username / password */
    val authFailed: Boolean,
    /** only ONVIF refused the login (Hikvision: ONVIF has its own users) */
    val onvifAuthFailed: Boolean = false,
    /** number of channels (video inputs) the device has: > 1 = NVR / DVR */
    val channels: Int = 1,
    /** Hikvision's own answer about the login (null = not a Hikvision or not reachable over ISAPI) */
    val hik: Hikvision.Check? = null,
    /** every request and its answer code (for the user, when something fails) */
    val trace: List<String> = emptyList(),
    /** short answer codes, e.g. "HTTP 401", "RTSP 404" */
    val codes: List<String> = emptyList(),
)

/**
 * Finds the highest-quality stream of a camera:
 * 1. ONVIF: asks the camera for all its profiles, sorted by resolution (of the chosen channel on an NVR).
 * 2. Otherwise tries the brand's / common RTSP paths and reads each stream's real resolution from its SDP.
 *
 * Wrong passwords are tried as few times as possible: Hikvision and others lock the login for up to
 * 30 minutes after a few failures, and then even the right password is refused.
 */
object StreamFinder {
    /** stop probing after this many refused logins */
    private const val AUTH_FAIL_BUDGET = 2

    /**
     * @param onvifPorts extra ports to try ONVIF on (e.g. open ports found by the network scan);
     *                   the camera's own onvifPort / onvifXaddr are always tried first.
     */
    suspend fun find(
        cam: Camera, onvifPorts: List<Int> = emptyList(), progress: (Int, Int) -> Unit = { _, _ -> },
    ): FindResult = withContext(Dispatchers.IO) {
        val logHost = cam.host.ifEmpty { runCatching { java.net.URI(cam.url).host }.getOrNull() ?: "" }
        NetLog.start(logHost)
        val r = try { findInner(cam, onvifPorts, progress) } catch (e: Exception) {
            NetLog.add(logHost, "error: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
        val (lines, codes) = NetLog.stop(logHost)
        val head = buildList {
            add("host=$logHost brand=${cam.brand} channel=${cam.channel} user=\"${cam.username}\" password: ${cam.password.length} characters" +
                if (Creds.needsCleaning(cam.password) || Creds.needsCleaning(cam.username)) " (cleaned: Kurdish/Arabic digits or hidden marks)" else "")
        }
        (r ?: FindResult(emptyList(), "", null, "", "", false)).copy(trace = head + lines, codes = codes)
    }

    private suspend fun findInner(
        cam: Camera, onvifPorts: List<Int>, progress: (Int, Int) -> Unit,
    ): FindResult = withContext(Dispatchers.IO) {
        val cam = cam.copy(username = Creds.clean(cam.username), password = Creds.clean(cam.password))
        val streams = mutableListOf<StreamInfo>()
        var device: Map<String, String>? = null
        var ptz = ""
        var xaddr = ""
        var channels = 1
        var onvifAuth = false
        val authFails = AtomicInteger(0)
        var hik: Hikvision.Check? = null
        var hikRefused = false

        // Hikvision first, over its own protocol: one request tells if the login is right, wrong or locked
        if (cam.host.isNotEmpty() && cam.brand in setOf("hikvision", "generic", "onvif")) {
            // never on ONVIF-only ports (Xiongmai 8899, Tapo 2020) or Hikvision's SDK port 8000: an extra request
            // there can block a weak ONVIF server
            for (port in listOf(80, 8080, cam.onvifPort).filter { it > 0 && it !in setOf(8000, 8899, 2020) }.distinct()) {
                val c = Hikvision.check(cam.host, port, cam.username, cam.password)
                if (c.login == Hikvision.Login.NOT_HIKVISION) continue
                hik = c
                break
            }
            val h = hik
            if (h != null && h.login != Hikvision.Login.OK) {
                val tryRtspOnce = h.login == Hikvision.Login.WRONG && (h.triesLeft < 0 || h.triesLeft >= 3)
                if (!tryRtspOnce) {
                    // locked / not activated / almost locked: no more attempts (they would only lengthen a lock-out)
                    return@withContext FindResult(emptyList(), "", null, "", "", true, false, 1, h)
                }
                // the web login was refused: RTSP gets ONE try (other apps sign in over RTSP)
                NetLog.add(cam.host, "ISAPI refused the login: trying RTSP once")
                authFails.set(AUTH_FAIL_BUDGET - 1)
                hikRefused = true
            }
            if (h != null) runCatching { Hikvision.info(cam.host, h.port, cam.username, cam.password) }.getOrNull()?.let { info ->
                device = mapOf("Manufacturer" to "Hikvision", "Model" to info.model, "Name" to info.name)
                val mains = info.channels.filter { it.id % 100 == 1 }.sortedBy { it.id }
                channels = mains.size.coerceAtLeast(1)
                val main = mains.firstOrNull { it.id == cam.channel * 100 + 1 } ?: mains.getOrNull(cam.channel - 1) ?: mains.firstOrNull()
                if (main != null) {
                    val url = "rtsp://${cam.host}:${info.rtspPort}/Streaming/Channels/${main.id}"
                    streams += StreamInfo(url, main.width, main.height, main.codec, "Hikvision ISAPI")
                    info.channels.filter { it.id / 100 == main.id / 100 && it.id != main.id }.sortedBy { it.id }.forEach { sub ->
                        streams += StreamInfo("rtsp://${cam.host}:${info.rtspPort}/Streaming/Channels/${sub.id}", sub.width, sub.height, sub.codec, "Hikvision ISAPI")
                    }
                }
            }
        }

        if (cam.host.isNotEmpty() && !hikRefused && (streams.isEmpty() || hik?.login == Hikvision.Login.OK)) {
            val attempts = mutableListOf<Pair<Int, String>>(cam.onvifPort to cam.onvifXaddr)
            onvifPorts.filter { it != cam.onvifPort }.forEach { attempts += it to "" }
            for ((port, xa) in attempts) {
                if (xa.isEmpty() && port <= 0) continue
                for (attempt in 0..1) try {
                    val c = OnvifClient(cam.host, port, cam.username, cam.password, xa)
                    device = c.connect()
                    xaddr = c.deviceUrl
                    NetLog.add(cam.host, "ONVIF ${c.deviceUrl}: ${device?.values?.filter { it.isNotBlank() }?.joinToString(" ")} media=${c.mediaUrl}")
                    val all = c.sortedProfiles()
                    NetLog.add(cam.host, "ONVIF profiles: ${all.size} " + all.joinToString { "${it.token}(${it.width}x${it.height} ${it.encoding})" }, "ONVIF profiles ${all.size}")
                    // NVR / DVR: one video source per channel, in the device's order
                    val sources = c.profiles().map { it.sourceToken }.filter { it.isNotEmpty() }.distinct()
                    val profiles = if (sources.size > 1) {
                        val src = sources[(cam.channel - 1).coerceIn(0, sources.size - 1)]
                        all.filter { it.sourceToken == src }
                    } else all
                    if (c.ptzUrl.isNotEmpty()) ptz = profiles.firstOrNull { it.hasPtz }?.token ?: ""
                    if (streams.isNotEmpty()) break // Hikvision ISAPI already gave the streams; ONVIF only for PTZ
                    if (sources.size > 1) channels = sources.size
                    for (p in profiles) {
                        val uri = runCatching { c.streamUri(p.token) }
                            .onFailure { NetLog.add(cam.host, "ONVIF GetStreamUri ${p.token} → ${it.message}", "ONVIF GetStreamUri error") }
                            .onSuccess { NetLog.add(cam.host, "ONVIF GetStreamUri ${p.token} → \"$it\"") }
                            .getOrNull() ?: continue
                        if (uri.isNotEmpty() && streams.none { it.url == uri })
                            streams.add(StreamInfo(uri, p.width, p.height, p.encoding, "ONVIF ${p.name}"))
                    }
                    break
                } catch (e: OnvifException) {
                    NetLog.add(cam.host, "ONVIF port $port → ${e.message}", "ONVIF " + (e.message ?: "?").take(40))
                    // one refused ONVIF login is enough: more tries only count towards the lock-out
                    if (e.message?.contains("auth", true) == true) { onvifAuth = true; break }
                    // slow ONVIF servers: one more try after a pause
                    if (attempt == 0 && e.message?.contains("Timeout", true) == true) { Thread.sleep(1000); continue }
                    break
                }
                if (onvifAuth || streams.isNotEmpty() || device != null) break
            }
        }

        if (streams.isEmpty() && cam.host.isNotEmpty()) {
            val brand = if (cam.brand == "onvif") "generic" else cam.brand
            val urls = Brands.candidateUrls(brand, cam.host, cam.port, cam.channel).filter { "{user}" !in it }.toMutableList()
            if (brand != "generic") Brands.candidateUrls("generic", cam.host, if (cam.port > 0) cam.port else 554, cam.channel)
                .forEach { if (it !in urls) urls.add(it) }
            val done = AtomicInteger(0)
            val onAuthFail = { authFails.incrementAndGet(); Unit }
            // Xiongmai (iCSee / XMEye): the login is inside the address and their RTSP often refuses Digest
            // even with the right password. Asked without a Digest answer, so a refusal is not a failed login.
            val xm = Brands.XM_PATHS.map { Brands.withCreds(it.replace("{host}", cam.host).replace("{port}", (if (cam.port > 0) cam.port else 554).toString())
                .replace("{ch}", cam.channel.coerceAtLeast(1).toString()), cam.username, cam.password) }
            for (u in xm) {
                val info = RtspProbe.check(u, "", "") ?: continue
                NetLog.add(cam.host, "Xiongmai (iCSee/XMEye) address works", "XMEye OK")
                streams += info
                // the sub stream: same address with stream=1
                val sub = u.replace("stream=0", "stream=1")
                RtspProbe.check(sub, "", "")?.let { streams += it }
                break
            }
            val xmFound = streams.isNotEmpty()
            var budget = AUTH_FAIL_BUDGET
            fun probe(u: String): StreamInfo? {
                if (xmFound || authFails.get() >= budget) return null
                return RtspProbe.check(u, cam.username, cam.password, onAuthFail).also { progress(done.incrementAndGet(), urls.size) }
            }
            // the most likely URL first, alone: a refused login here stops the search early
            val found = mutableListOf<Pair<Int, StreamInfo>>()
            probe(urls[0])?.let { found += 0 to it }
            // many cameras (e.g. Xiongmai / iCSee) answer 401 for a WRONG PATH even with the right password:
            // then every path must be tried, like the first versions did. Only brands that lock the account
            // after wrong logins (Hikvision, Dahua) keep the small limit.
            if (found.isEmpty() && authFails.get() > 0 && !hikRefused && hik == null && !locksLogins(RtspProbe.lastChallenge)) {
                budget = Int.MAX_VALUE
                NetLog.add(cam.host, "401 does not prove a wrong password on this camera (realm is not Hikvision/Dahua): trying every path")
            }
            if (found.isEmpty() && authFails.get() > 0 && urls.size > 1) probe(urls[1])?.let { found += 1 to it }
            val start = if (found.isEmpty() && authFails.get() > 0) 2 else 1
            if (authFails.get() < budget && !(found.isNotEmpty() && brand != "generic")) {
                val sem = Semaphore(if (budget == Int.MAX_VALUE) 6 else 4)
                found += coroutineScope {
                    urls.drop(start).mapIndexed { i, u ->
                        async { sem.withPermit { probe(u)?.let { (i + start) to it } } }
                    }.awaitAll().filterNotNull()
                }
            }
            // highest resolution first; when unknown keep the template order (main stream is listed first)
            streams += found.sortedWith(compareByDescending<Pair<Int, StreamInfo>> { it.second.pixels }.thenBy { it.first })
                .map { it.second }
        } else if (cam.host.isEmpty() && cam.url.isNotEmpty()) {
            RtspProbe.check(cam.url, cam.username, cam.password) { authFails.incrementAndGet() }?.let { streams += it }
        }
        FindResult(streams, findSub(streams, cam), device, ptz, xaddr, authFails.get() > 0 && streams.isEmpty(), onvifAuth, channels, hik)
    }

    /** Hikvision ("IP Camera(...)", "Hikvision", "HikvisionDS") and Dahua ("Login to ...") lock after wrong logins */
    private fun locksLogins(challenge: String): Boolean {
        val c = challenge.lowercase()
        return "ip camera" in c || "hikvision" in c || "login to" in c || "dahua" in c || "ds-" in c
    }

    /**
     * Other channels of an NVR / DVR found by RTSP (no ONVIF): rewrites the channel number in the URL of
     * channel 1 and keeps the ones that answer. Stops after several empty channels in a row.
     */
    suspend fun findChannels(cam: Camera, firstUrl: String, max: Int = 32): List<Pair<Int, StreamInfo>> = withContext(Dispatchers.IO) {
        if (Brands.channelUrl(firstUrl, 2) == null) return@withContext emptyList()
        val out = mutableListOf<Pair<Int, StreamInfo>>()
        var misses = 0
        var n = 2
        while (n <= max && misses < 4) {
            // 4 at a time
            val batch = (n until minOf(n + 4, max + 1)).toList()
            val res = coroutineScope {
                batch.map { ch ->
                    async {
                        val u = Brands.channelUrl(firstUrl, ch) ?: return@async null
                        val authFailed = AtomicBoolean(false)
                        RtspProbe.check(u, cam.username, cam.password) { authFailed.set(true) }?.let { ch to it }
                    }
                }.awaitAll()
            }
            for (r in res) if (r == null) misses++ else { misses = 0; out += r }
            n += batch.size
        }
        out
    }

    /** Smallest real stream (>= 320 px wide) that is smaller than the main one; else the brand's sub-stream URL if it answers. */
    private fun findSub(streams: List<StreamInfo>, cam: Camera): String {
        val main = streams.firstOrNull() ?: return ""
        streams.drop(1).filter { it.width >= 320 && it.pixels in 1 until main.pixels }
            .minByOrNull { it.pixels }?.let { return it.url }
        val guess = Brands.guessSubUrl(main.url) ?: return ""
        if (guess == main.url) return ""
        val info = RtspProbe.check(guess, cam.username, cam.password) ?: return ""
        return if (main.pixels == 0 || info.pixels == 0 || info.pixels < main.pixels) guess else ""
    }
}
