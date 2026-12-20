package com.mn.kurdcast.common

import java.net.Inet4Address
import java.net.NetworkInterface

object Net {
    /** The device's own IPv4 on Wi-Fi/Ethernet (site-local), e.g. 192.168.1.20. */
    fun localIp(): String? = try {
        val list = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
        list.flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    } catch (e: Exception) { null }
}
