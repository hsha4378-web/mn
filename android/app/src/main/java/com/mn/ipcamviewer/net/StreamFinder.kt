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

class FindResult(
    val streams: List<StreamInfo>,
    /** smaller stream for grid tiles ("" = none found) */
    val subUrl: String,
    val device: Map<String, String>?,
    val ptzProfile: String,
    val onvifXaddr: String,
    val authFailed: Boolean,
)

/**
 * Finds the highest-quality stream of a camera:
 * 1. ONVIF: asks the camera for all its profiles, sorted by resolution.
 * 2. Otherwise tries the brand's / common RTSP paths and reads each stream's real resolution from its SDP.
 */
object StreamFinder {
    /**
     * @param onvifPorts extra ports to try ONVIF on (e.g. open ports found by the network scan);
     *                   the camera's own onvifPort / onvifXaddr are always tried first.
     */
    suspend fun find(
        cam: Camera, onvifPorts: List<Int> = emptyList(), progress: (Int, Int) -> Unit = { _, _ -> },
    ): FindResult = withContext(Dispatchers.IO) {
        val streams = mutableListOf<StreamInfo>()
        var device: Map<String, String>? = null
        var ptz = ""
        var xaddr = ""
        val authFailed = AtomicBoolean(false)

        if (cam.host.isNotEmpty()) {
            val attempts = mutableListOf<Pair<Int, String>>(cam.onvifPort to cam.onvifXaddr)
            onvifPorts.filter { it != cam.onvifPort }.forEach { attempts += it to "" }
            for ((port, xa) in attempts) {
                if (xa.isEmpty() && port <= 0) continue
                try {
                    val c = OnvifClient(cam.host, port, cam.username, cam.password, xa)
                    device = c.connect()
                    xaddr = c.deviceUrl
                    val profiles = c.sortedProfiles()
                    if (c.ptzUrl.isNotEmpty()) ptz = profiles.firstOrNull { it.hasPtz }?.token ?: ""
                    for (p in profiles) {
                        val uri = runCatching { c.streamUri(p.token) }.getOrNull() ?: continue
                        if (uri.isNotEmpty() && streams.none { it.url == uri })
                            streams.add(StreamInfo(uri, p.width, p.height, p.encoding, "ONVIF ${p.name}"))
                    }
                    break
                } catch (e: OnvifException) {
                    if (e.message?.contains("auth", true) == true) { authFailed.set(true); break }
                }
            }
        }

        if (streams.isEmpty() && cam.host.isNotEmpty()) {
            val brand = if (cam.brand == "onvif") "generic" else cam.brand
            val urls = Brands.candidateUrls(brand, cam.host, cam.port, cam.channel).toMutableList()
            if (brand != "generic") Brands.candidateUrls("generic", cam.host, if (cam.port > 0) cam.port else 554, cam.channel)
                .forEach { if (it !in urls) urls.add(it) }
            val done = AtomicInteger(0)
            val sem = Semaphore(6)
            val found = coroutineScope {
                urls.mapIndexed { i, u ->
                    async {
                        sem.withPermit {
                            val r = RtspProbe.check(u, cam.username, cam.password) { authFailed.set(true) }
                            progress(done.incrementAndGet(), urls.size)
                            r?.let { i to it }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            // highest resolution first; when unknown keep the template order (main stream is listed first)
            streams += found.sortedWith(compareByDescending<Pair<Int, StreamInfo>> { it.second.pixels }.thenBy { it.first })
                .map { it.second }
        } else if (cam.host.isEmpty() && cam.url.isNotEmpty()) {
            RtspProbe.check(cam.url, cam.username, cam.password) { authFailed.set(true) }?.let { streams += it }
        }
        FindResult(streams, findSub(streams, cam), device, ptz, xaddr, authFailed.get())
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
