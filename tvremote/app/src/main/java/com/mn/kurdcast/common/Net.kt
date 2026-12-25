package com.mn.kurdcast.common

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.SocketFactory

object Net {
    /** Mobile data and VPN: not the home network. */
    fun isMobile(name: String) = listOf("rmnet", "ccmni", "pdp", "ppp", "tun", "ipsec", "v4-rmnet", "wwan", "dummy", "seth").any { name.startsWith(it) }

    private fun addresses(): List<String> = try {
        val list = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !isMobile(it.name) }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
        list.flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.mapNotNull { it.hostAddress }
    } catch (e: Exception) { emptyList() }

    /** The device's own IPv4 on Wi-Fi/Ethernet (site-local), e.g. 192.168.1.20. */
    fun localIp(): String? = lanIps().firstOrNull() ?: addresses().firstOrNull()

    // ---------- the home network ----------
    // Android sends everything over mobile data (or a VPN) when the Wi-Fi has no internet: the TV would never be reached.
    private val lans = ConcurrentHashMap<Network, List<String>>()
    private var cm: ConnectivityManager? = null

    private fun lanIps() = lans.values.flatten()
    val onLan get() = lans.isNotEmpty()

    /** Keeps track of the Wi-Fi/cable networks. */
    @Synchronized fun watch(ctx: Context) {
        if (cm != null) return
        val c = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm = c
        fun read(n: Network, p: android.net.LinkProperties?) {
            if (p != null) lans[n] = p.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) = read(n, c.getLinkProperties(n))
            override fun onLinkPropertiesChanged(n: Network, p: android.net.LinkProperties) = read(n, p)
            override fun onLost(n: Network) { lans.remove(n) }
        }
        try {
            @Suppress("DEPRECATION")
            for (n in c.allNetworks) c.getNetworkCapabilities(n)?.let {
                if ((it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) read(n, c.getLinkProperties(n))
            }
            c.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
        } catch (e: Exception) { Diag.log("net", e.toString()) }
    }

    /** The network to ask for by name, when Android would send the TV's traffic somewhere else; else null. */
    private fun forced(): Network? {
        val c = cm ?: return null
        val n = lans.keys.firstOrNull() ?: return null
        return try { if (android.os.Build.VERSION.SDK_INT < 23 || c.activeNetwork in lans.keys) null else { Socket().use { n.bindSocket(it) }; n } } catch (e: Exception) { null }
    }

    /** A connection to a device at home, never through a proxy. */
    fun open(url: String): HttpURLConnection = URL(url).let { u -> forced()?.openConnection(u, Proxy.NO_PROXY) ?: u.openConnection(Proxy.NO_PROXY) } as HttpURLConnection
    fun socket(): Socket = Socket().also { s -> forced()?.bindSocket(s) }

    val factory = object : SocketFactory() {
        override fun createSocket(): Socket = socket()
        private fun to(a: InetAddress, p: Int) = socket().also { try { it.connect(java.net.InetSocketAddress(a, p)) } catch (e: IOException) { it.close(); throw e } }
        override fun createSocket(h: String, p: Int): Socket = to(InetAddress.getByName(h), p)
        override fun createSocket(h: String, p: Int, l: InetAddress?, lp: Int): Socket = to(InetAddress.getByName(h), p)
        override fun createSocket(a: InetAddress, p: Int): Socket = to(a, p)
        override fun createSocket(a: InetAddress, p: Int, l: InetAddress?, lp: Int): Socket = to(a, p)
    }

    /** The first three numbers of each home network this device is in ("192.168.1"). */
    fun prefixes(): List<String> = prefixesOf(lanIps() + addresses())
    /** At most three, the Wi-Fi's own first. */
    fun prefixesOf(ips: List<String>): List<String> = ips.map { it.substringBeforeLast('.') }.distinct().take(3)
}
