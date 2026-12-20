package com.mn.kurdcast.phone

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Finds TV boxes: mDNS (fast) plus a scan of the /24 subnet (works on routers that block mDNS). */
class Discovery(ctx: Context, private val onFound: (Dev) -> Unit) {
    data class Dev(val name: String, val host: String, val port: Int, val id: String, val needsCode: Boolean)

    private val app = ctx.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val seen = ConcurrentHashMap<String, Dev>()
    private var listener: NsdManager.DiscoveryListener? = null
    private var lock: WifiManager.MulticastLock? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var pool = Executors.newFixedThreadPool(48)
    @Volatile private var stopped = false

    fun start() {
        stopped = false
        if (pool.isShutdown) pool = Executors.newFixedThreadPool(48)
        try {
            lock = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("kc-discover").apply { setReferenceCounted(false); acquire() }
        } catch (e: Exception) { }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onServiceFound(s: NsdServiceInfo) { main.post { resolveQueue.addLast(s); nextResolve() } }
        }
        listener = l
        try { nsd.discoverServices(Protocol.NSD_TYPE, NsdManager.PROTOCOL_DNS_SD, l) } catch (e: Exception) { }
        scanSubnet()
    }

    @Suppress("DEPRECATION")
    private fun nextResolve() {
        if (resolving || stopped) return
        val s = resolveQueue.removeFirstOrNull() ?: return
        resolving = true
        try {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(si: NsdServiceInfo, e: Int) { main.post { resolving = false; nextResolve() } }
                override fun onServiceResolved(si: NsdServiceInfo) {
                    val h = si.host?.hostAddress
                    if (h != null && !h.contains(':')) pool.execute { probe(h, si.port) }
                    main.post { resolving = false; nextResolve() }
                }
            })
        } catch (e: Exception) { resolving = false }
    }

    private fun scanSubnet() {
        val ip = Net.localIp() ?: return
        val prefix = ip.substringBeforeLast('.')
        for (i in 1..254) {
            val h = "$prefix.$i"
            if (h == ip) continue
            pool.execute { if (!stopped) probe(h, Protocol.PORT, 700) }
        }
    }

    private fun probe(host: String, port: Int, timeout: Int = 2000) {
        if (seen.containsKey(host)) return
        try {
            val o = JSONObject(Http.request("http://$host:$port/api/info", null, null, timeout).body)
            if (o.optString("app") != "kurdcast") return
            val d = Dev(o.optString("name", host), host, port, o.optString("id", host), o.optBoolean("code", true))
            if (seen.putIfAbsent(host, d) == null) main.post { if (!stopped) onFound(d) }
        } catch (e: Exception) { }
    }

    fun stop() {
        stopped = true
        listener?.let { try { nsd.stopServiceDiscovery(it) } catch (e: Exception) { } }
        listener = null
        try { lock?.release() } catch (e: Exception) { }
        pool.shutdownNow()
        pool.awaitTermination(10, TimeUnit.MILLISECONDS)
    }
}
