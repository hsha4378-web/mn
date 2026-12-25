package com.mn.kurdcast.phone

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import com.mn.kurdcast.common.Adb
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Finds TV boxes until it is stopped: mDNS (fast) plus scans of the home network (works on routers that block mDNS).
 * [onClosed]: a device that takes ADB orders but where KurdCast does not answer, so it is probably not open.
 */
class Discovery(ctx: Context, private val onClosed: ((String) -> Unit)? = null, private val onFound: (Dev) -> Unit) {
    data class Dev(val name: String, val host: String, val port: Int, val id: String, val needsCode: Boolean)

    private val app = ctx.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val seen = ConcurrentHashMap<String, Dev>()
    private val closed = ConcurrentHashMap.newKeySet<String>()
    private var listener: NsdManager.DiscoveryListener? = null
    private var lock: WifiManager.MulticastLock? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private val pool = Executors.newFixedThreadPool(48)
    /** Not behind the scan's queue. */
    private val quick = Executors.newFixedThreadPool(3)
    @Volatile private var stopped = false

    fun start() {
        Net.watch(app)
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
        TvClient.host?.let { h -> go(quick) { probe(h, TvClient.port, 3000) } }
        Thread({ scan() }, "scan").start()
    }

    private fun go(on: java.util.concurrent.ExecutorService, work: () -> Unit) { try { on.execute { if (!stopped) work() } } catch (e: java.util.concurrent.RejectedExecutionException) { } }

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
                    if (h != null && !h.contains(':')) go(quick) { probe(h, si.port, 3000) }
                    main.post { resolving = false; nextResolve() }
                }
            })
        } catch (e: Exception) { resolving = false }
    }

    /** Every address, again and again: a box waking its Wi-Fi up misses the first try, and KurdCast may be opened later. */
    private fun scan() {
        var round = 0
        try {
            while (!stopped) {
                round++
                val nets = Net.prefixes(); val own = Net.localIp()
                if (round == 1) Diag.log("find", "own IP ${own ?: "-"}, looking in " + nets.joinToString { "$it.*" })
                val hosts = nets.flatMap { n -> (1..254).map { "$n.$it" } }.filter { it != own && !seen.containsKey(it) }
                val left = java.util.concurrent.CountDownLatch(hosts.size)
                for (h in hosts) go(pool) { try { if (!probe(h, Protocol.PORT, if (round == 1) 700 else 1500) && onClosed != null) adb(h) } finally { left.countDown() } }
                left.await(40, TimeUnit.SECONDS)
                if (round <= 2) Diag.log("find", "round $round: ${seen.size} found, ${closed.size} with ADB only")
                Thread.sleep(2500)
            }
        } catch (e: InterruptedException) { }
    }

    private fun probe(host: String, port: Int, timeout: Int): Boolean {
        if (seen.containsKey(host)) return true
        try {
            val o = JSONObject(Http.request("http://$host:$port/api/info", null, null, timeout).body)
            if (o.optString("app") != "kurdcast") return false
            val d = Dev(o.optString("name", host), host, port, o.optString("id", host), o.optBoolean("code", true))
            if (seen.putIfAbsent(host, d) == null) main.post { if (!stopped) onFound(d) }
            return true
        } catch (e: Exception) { return false }
    }

    private fun adb(host: String) {
        if (host in closed) return
        try { Net.socket().use { it.connect(InetSocketAddress(host, Adb.PORT), 700) } } catch (e: Exception) { return }
        if (closed.add(host)) main.post { if (!stopped && !seen.containsKey(host)) onClosed?.invoke(host) }
    }

    fun stop() {
        stopped = true
        listener?.let { try { nsd.stopServiceDiscovery(it) } catch (e: Exception) { } }
        listener = null
        try { lock?.release() } catch (e: Exception) { }
        pool.shutdownNow(); quick.shutdownNow()
    }
}
