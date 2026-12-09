package com.mn.ipcamviewer.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicInteger

/**
 * Finds EVERY device on the phone's network (not only cameras): a host answers when one of the
 * common ports is open, or when it actively refuses a connection (a refusal also proves it exists).
 * Web pages (HTTP/HTTPS) are recognised and their title / server name is read.
 */
object LanScan {
    data class Web(val port: Int, val https: Boolean, val title: String, val server: String) {
        val url get() = (if (https) "https://" else "http://") + "%s" + (if ((https && port == 443) || (!https && port == 80)) "" else ":$port") + "/"
        fun urlFor(host: String) = url.format(host)
    }

    data class Host(
        val ip: String,
        val ports: List<Int>,
        val name: String = "",
        val web: List<Web> = emptyList(),
        val isPhone: Boolean = false,
        val isGateway: Boolean = false,
    ) {
        val kind: String get() = when {
            554 in ports || 8554 in ports || 37777 in ports || 34567 in ports || 8000 in ports -> "camera"
            isGateway -> "router"
            else -> ""
        }
        val sortKey: Long get() = ip.split('.').fold(0L) { a, s -> a * 256 + (s.toIntOrNull() ?: 0) }
    }

    /** web ports first: they are shown as "open in browser" */
    private val WEB_PORTS = listOf(80, 443, 8080, 8443, 8081, 8888, 81, 5000, 8000, 9000)
    private val OTHER_PORTS = listOf(554, 8554, 37777, 34567, 22, 23, 21, 53, 139, 445, 3389, 5353, 62078, 7547, 1883, 8008, 8009)
    val ALL_PORTS = (WEB_PORTS + OTHER_PORTS).distinct()

    private enum class Probe { OPEN, REFUSED, NONE }

    private fun probe(host: String, port: Int, timeoutMs: Int): Probe = try {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
        Probe.OPEN
    } catch (e: ConnectException) {
        // "Connection refused" = the host is there, the port is just closed
        if (e.message?.contains("refused", true) == true) Probe.REFUSED else Probe.NONE
    } catch (e: Exception) {
        Probe.NONE
    }

    fun gateway(): String? = runCatching {
        // the router is almost always .1 of the phone's subnet; /proc/net/route gives the real one when readable
        java.io.File("/proc/net/route").readLines().drop(1).map { it.trim().split(Regex("\\s+")) }
            .firstOrNull { it.size > 2 && it[1] == "00000000" && it[2] != "00000000" }
            ?.let { r -> val g = r[2].toLong(16); "${g and 255}.${(g shr 8) and 255}.${(g shr 16) and 255}.${(g shr 24) and 255}" }
    }.getOrNull()

    fun localIpv4(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.name.startsWith("rmnet") && !it.name.startsWith("ccmni") && !it.name.startsWith("tun") }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .mapNotNull { it.hostAddress }
        .filter { !it.startsWith("127.") }

    /** ports that almost every kind of device has: enough to find it (a refusal also counts) */
    private val QUICK_PORTS = listOf(80, 443, 554, 8000, 22, 445, 62078, 53)

    suspend fun scan(
        progress: (Int, Int) -> Unit,
        onFound: (Host) -> Unit,
    ): List<Host> {
        val own = localIpv4()
        val gw = gateway()
        val targets = own.flatMap { ip -> val b = ip.substringBeforeLast('.'); (1..254).map { "$b.$it" } }.distinct()
        val done = AtomicInteger()
        // blocking connects need their own threads: the shared IO pool runs only 64 at a time
        val pool = java.util.concurrent.Executors.newFixedThreadPool(256)
        val dispatcher = pool.asCoroutineDispatcher()
        try {
            return withContext(dispatcher) {
                targets.map { ip ->
                    async {
                        val h = if (ip in own) Host(ip, emptyList(), isPhone = true) else probeHost(ip, gw)
                        progress(done.incrementAndGet(), targets.size)
                        h?.also(onFound)
                    }
                }.awaitAll().filterNotNull()
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private suspend fun probeHost(ip: String, gw: String?): Host? = coroutineScope {
        // 1) a quick look: a few common ports and a ping, all at once
        val ping = async { runCatching { InetAddress.getByName(ip).isReachable(700) }.getOrDefault(false) }
        val quick = QUICK_PORTS.map { p -> async { p to probe(ip, p, 350) } }.awaitAll()
        val alive = quick.any { it.second != Probe.NONE } || ping.await()
        if (!alive) return@coroutineScope null
        // 2) only for devices that exist: the other ports, with a longer wait
        val rest = (ALL_PORTS - QUICK_PORTS.toSet()).map { p -> async { p to probe(ip, p, 700) } }.awaitAll()
        val open = (quick + rest).filter { it.second == Probe.OPEN }.map { it.first }.sorted()
        Host(ip, open, isGateway = ip == gw)
    }

    /** reads the page title / server of each web port, and the device's network name */
    suspend fun details(h: Host): Host = withContext(Dispatchers.IO) {
        val webs = h.ports.filter { it in WEB_PORTS }.mapNotNull { port ->
            web(h.ip, port, https = port == 443 || port == 8443)
        }
        val name = withTimeoutOrNull(1500) {
            runCatching { InetAddress.getByName(h.ip).canonicalHostName }.getOrNull()?.takeIf { it != h.ip } ?: ""
        } ?: ""
        h.copy(web = webs, name = name)
    }

    private fun web(ip: String, port: Int, https: Boolean): Web? {
        val scheme = if (https) "https" else "http"
        return try {
            val c = java.net.URL("$scheme://$ip:$port/").openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 2500; c.readTimeout = 2500
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            val code = c.responseCode
            val server = c.getHeaderField("Server") ?: ""
            val auth = c.getHeaderField("WWW-Authenticate") ?: ""
            val body = runCatching {
                (if (code < 400) c.inputStream else c.errorStream)?.use { s -> val buf = ByteArray(32768); var n = 0
                    while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                    String(buf, 0, n, Charsets.UTF_8) }
            }.getOrNull() ?: ""
            c.disconnect()
            // a non-HTTP service on this port (e.g. Hikvision SDK 8000) gives no status line
            if (code <= 0) return null
            val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(body)?.groupValues?.get(1)?.trim()?.replace(Regex("\\s+"), " ")?.take(60)
                ?: Regex("realm=\"([^\"]+)\"").find(auth)?.groupValues?.get(1) ?: ""
            Web(port, https, title, server.take(40))
        } catch (e: javax.net.ssl.SSLException) {
            Web(port, true, "", "") // self-signed certificate (normal on local devices): the browser asks the user
        } catch (e: Exception) { null }
    }
}
