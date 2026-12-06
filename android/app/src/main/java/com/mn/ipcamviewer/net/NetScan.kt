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

    suspend fun scan(progress: (Int, Int) -> Unit = { _, _ -> }): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val own = localIpv4()
        val targets = own.flatMap { ip ->
            val base = ip.substringBeforeLast('.')
            (1..254).map { "$base.$it" }
        }.distinct().filter { it !in own }
        val done = AtomicInteger(0)
        val sem = Semaphore(64)
        coroutineScope {
            targets.map { host ->
                async {
                    sem.withPermit {
                        val ports = listOf(554, 8554).filter { open(host, it, 400) }
                        progress(done.incrementAndGet(), targets.size)
                        if (ports.isEmpty()) null
                        else DiscoveredDevice(host, ports.first(), onvif = false, ports = ports)
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }
}
