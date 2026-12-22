package com.mn.kurdcast.tv

import android.content.Context
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Dial
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/** Answers the YouTube app's search for TVs on the network. TvService holds the multicast lock. */
class DialDiscovery(ctx: Context) {
    private val uuid = Prefs(ctx).dialUuid
    @Volatile private var stop = false
    @Volatile private var socket: MulticastSocket? = null

    fun start() { Thread({ loop() }, "dial").apply { isDaemon = true }.start() }
    fun stop() { stop = true; try { socket?.close() } catch (e: Exception) { } }

    private fun loop() {
        var lastErr = ""
        while (!stop) {
            val ip = Net.localIp()
            if (ip == null) { sleep(5000); continue }
            try { listen(ip); lastErr = "" }
            catch (e: Exception) {
                if (stop) return
                if (e.toString() != lastErr) { lastErr = e.toString(); Diag.log("dial", "discovery: $e") }
                sleep(5000)
            }
        }
    }

    private fun sleep(ms: Long) = try { Thread.sleep(ms) } catch (e: InterruptedException) { }

    /** Runs until the TV gets another address or the service stops. */
    private fun listen(ip: String) {
        val base = "http://$ip:${Protocol.PORT}"
        val group = InetAddress.getByName(Dial.GROUP)
        val s = MulticastSocket(null as java.net.SocketAddress?)
        socket = s
        s.use {
            s.reuseAddress = true
            s.bind(InetSocketAddress(Dial.PORT))
            val nif = NetworkInterface.getByInetAddress(InetAddress.getByName(ip))
            if (nif != null) { s.networkInterface = nif; s.joinGroup(InetSocketAddress(group, Dial.PORT), nif) }
            else @Suppress("DEPRECATION") s.joinGroup(group)
            s.soTimeout = 15_000
            Diag.log("dial", "visible to YouTube as a TV at $ip")
            val hello = Dial.alive(base, uuid).toByteArray()
            repeat(2) { s.send(DatagramPacket(hello, hello.size, group, Dial.PORT)) }
            val buf = ByteArray(4096)
            while (!stop) {
                val p = DatagramPacket(buf, buf.size)
                try { s.receive(p) } catch (e: SocketTimeoutException) {
                    if (Net.localIp() != ip) return
                    continue
                }
                for (r in Dial.searchReplies(String(p.data, 0, p.length, Charsets.UTF_8), base, uuid)) {
                    val b = r.toByteArray()
                    try { s.send(DatagramPacket(b, b.size, p.socketAddress)) } catch (e: java.io.IOException) { }
                }
            }
        }
    }
}
