package com.mn.ipcamviewer.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/** Scans the phone's Wi-Fi /24 subnet for devices with an open RTSP port. */
object NetScan {
    fun localIpv4(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .mapNotNull { it.hostAddress }
        .filter { !it.startsWith("127.") }

    private fun open(host: String, port: Int, timeoutMs: Int) = try {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
        true
    } catch (e: Exception) {
        false
    }

    /** Ports that identify a camera / NVR (RTSP, ONVIF, vendor SDK ports). */
    val CAMERA_PORTS = listOf(554, 8554, 37777, 34567, 8899, 2020, 9000)
    /** Web/ONVIF ports, only checked on hosts that look like cameras. */
    val ONVIF_PORTS = listOf(80, 8080, 8000, 8899, 2020)

    fun brandFromPorts(ports: List<Int>): String = when {
        37777 in ports -> "dahua"
        9000 in ports -> "reolink"
        2020 in ports -> "tapo"
        34567 in ports -> "xmeye" // Xiongmai DVR-IP port: iCSee / XMEye cameras
        else -> ""
    }

    /** Scans the phone's /24 subnets; reports each camera as soon as it is found. */
    suspend fun scan(
        progress: (Int, Int) -> Unit = { _, _ -> },
        onFound: (DiscoveredDevice) -> Unit = {},
    ): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val own = localIpv4()
        val targets = own.flatMap { ip ->
            val base = ip.substringBeforeLast('.')
            (1..254).map { "$base.$it" }
        }.distinct().filter { it !in own }
        val done = AtomicInteger(0)
        val sem = Semaphore(128)
        coroutineScope {
            targets.map { host ->
                async {
                    val d = probeHost(host, sem)
                    progress(done.incrementAndGet(), targets.size)
                    d?.also(onFound)
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** Checks one host; returns a device when it has a camera port open. */
    suspend fun probeHost(host: String, sem: Semaphore = Semaphore(16)): DiscoveredDevice? = coroutineScope {
        val camPorts = CAMERA_PORTS.map { port -> async { sem.withPermit { if (open(host, port, 350)) port else null } } }
            .awaitAll().filterNotNull()
        if (camPorts.isEmpty()) return@coroutineScope null
        val web = ONVIF_PORTS.filter { it !in camPorts && open(host, it, 350) }
        val ports = (camPorts + web).distinct().sorted()
        val rtsp = ports.firstOrNull { it == 554 || it == 8554 } ?: 0
        DiscoveredDevice(host, rtsp, onvif = false, ports = ports, brandHint = brandFromPorts(ports))
    }
}
