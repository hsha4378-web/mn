package com.mn.kurdcast.common

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ad and tracker blocking for both browsers: a built-in list plus a big public hosts list
 * (StevenBlack, ~100k domains) downloaded once a week and kept on the device.
 */
object AdBlock {
    private val builtIn = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "imasdk.googleapis.com",
        "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "onclickads.net", "onclkds.com", "exoclick.com",
        "exosrv.com", "juicyads.com", "adsterra.com", "adsterratech.com", "highperformanceformat.com", "profitablecpmrate.com",
        "hilltopads.net", "clickadu.com", "adcash.com", "mgid.com", "taboola.com", "outbrain.com", "revcontent.com",
        "trafficjunky.net", "a-ads.com", "yllix.com", "admaven.com", "ad-maven.com", "monetag.com", "pushame.com",
        "realsrv.com", "tsyndicate.com", "adnxs.com", "rubiconproject.com", "pubmatic.com", "criteo.com", "zedo.com",
        "betterads.co", "dolohen.com", "acint.net", "galaksion.com", "richpush.co", "pushground.com", "evadav.com",
        "popunder.net", "adskeeper.com", "bidvertiser.com", "infolinks.com", "media.net", "adf.ly", "shorte.st",
        "ouo.io", "linkvertise.com", "bc.vc", "clickaine.com", "pushprofit.net", "notifpush.com", "onesignal.com",
        "displayvertising.com", "whos.amung.us", "cpmstar.com", "adblade.com", "adform.net", "smartadserver.com",
        "spotxchange.com", "springserve.com", "teads.tv", "undertone.com", "yieldmo.com", "zemanta.com",
        "toprevenuegate.com", "effectivecpmnetwork.com", "effectiveratecpm.com", "highcpmrevenuenetwork.com",
        "profitablegatecpm.com", "cpmgatenetwork.com", "displaycontentnetwork.com",
    )
    @Volatile private var big: Set<String> = emptySet()
    private val loading = AtomicBoolean(false)

    private const val SOURCE = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    private const val WEEK = 7L * 24 * 3600 * 1000

    val size get() = builtIn.size + big.size

    fun isAd(url: String): Boolean {
        var host = UrlUtil.host(url).lowercase()
        if (host.isEmpty()) return false
        val b = big
        // check the host and every parent domain: a.b.ads.com → b.ads.com → ads.com
        while (true) {
            if (host in builtIn || host in b) return true
            val dot = host.indexOf('.')
            if (dot < 0 || host.indexOf('.', dot + 1) < 0) return false
            host = host.substring(dot + 1)
        }
    }

    /** Loads the saved list and refreshes it in the background when older than a week. */
    fun init(ctx: Context) {
        if (!loading.compareAndSet(false, true)) return
        val file = File(ctx.filesDir, "adhosts.txt")
        Thread {
            try {
                if (file.exists()) big = parse(file.readText())
                if (!file.exists() || System.currentTimeMillis() - file.lastModified() > WEEK) {
                    val c = URL(SOURCE).openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    if (c.responseCode == 200) {
                        val text = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                        val set = parse(text)
                        if (set.size > 1000) {
                            File(ctx.filesDir, "adhosts.tmp").apply { writeText(set.joinToString("\n")); renameTo(file) }
                            big = set
                        }
                    }
                    c.disconnect()
                }
                Diag.log("adblock", "hosts: $size")
            } catch (e: Exception) {
                Diag.log("adblock", "update failed: ${e.javaClass.simpleName}")
            } finally { loading.set(false) }
        }.start()
    }

    fun parse(text: String): Set<String> {
        val set = HashSet<String>(120_000)
        for (line in text.lineSequence()) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val parts = l.split(Regex("\\s+"))
            val host = (if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else if (parts.size == 1) parts[0] else continue).lowercase()
            if (host == "localhost" || host == "0.0.0.0" || host.endsWith(".local") || !host.contains('.')) continue
            set.add(host)
        }
        return set
    }
}
