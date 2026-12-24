package com.mn.kurdcast.phone

import android.content.Context
import android.os.Build
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.common.Adb
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Orders to the TV box over ADB, which work also when KurdCast is not running there. */
object TvAdb {
    private const val START = "input keyevent 224; am start -n com.mn.kurdcast/.LaunchActivity"
    private val busy = AtomicBoolean(false)

    private fun open(ctx: Context, addr: String, onAsk: () -> Unit): Adb {
        val (host, port) = Adb.parseAddress(addr) ?: throw Adb.Failed("io", "address")
        val key = synchronized(this) { Adb.key(File(ctx.noBackupFilesDir, "adbkey")) }
        return Adb.connect(host, port, key, "kurdcast@" + Build.MODEL.filter { it.isLetterOrDigit() || it == '-' }, onAsk)
    }

    /** Runs [work] on its own thread; [done] on the main thread gets null, or what went wrong. False: already working. */
    private fun run(done: (Adb.Failed?) -> Unit, work: () -> Unit): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        Thread({
            val err = try { work(); null } catch (e: Adb.Failed) { e } catch (e: Exception) { Adb.Failed("io", e.toString()) }
            Diag.log("adb", if (err == null) "done" else err.kind + ": " + err.message)
            busy.set(false)
            TvClient.ui { done(err) }
        }, "adb").start()
        return true
    }

    /** Wakes the box and opens KurdCast on it. */
    fun start(ctx: Context, addr: String, onAsk: () -> Unit, done: (Adb.Failed?) -> Unit): Boolean {
        val app = ctx.applicationContext
        return run(done) {
            open(app, addr) { TvClient.ui(onAsk) }.use { a ->
                val r = a.shell(START)
                if (r.contains("Error", true)) throw Adb.Failed("missing", r.trim().takeLast(200))
                allow(a)
            }
            Prefs(app).adbOk = true
            follow(addr)
        }
    }

    /** The router gave the TV a new address: talk to KurdCast there too, if it is the TV this phone is paired with. */
    private fun follow(addr: String) {
        val host = Adb.parseAddress(addr)?.first ?: return
        if (TvClient.host == null || TvClient.host == host) return
        repeat(8) {
            Thread.sleep(1000)
            val info = try { JSONObject(Http.request("http://$host:${Protocol.PORT}/api/info", null, null, 2000).body) } catch (e: Exception) { null }
            if (info != null) { if (info.optString("id") == TvClient.id) TvClient.ui { TvClient.updateHost(host); TvClient.connect() }; return }
        }
    }

    /** Lets KurdCast on the TV read its Download folder and install its own updates. Other Android versions ignore what they do not know. */
    private fun allow(a: Adb) {
        val p = "com.mn.kurdcast"
        a.shell("appops set $p MANAGE_EXTERNAL_STORAGE allow; appops set $p REQUEST_INSTALL_PACKAGES allow; pm grant $p android.permission.READ_EXTERNAL_STORAGE")
    }

    /**
     * Puts the new version in the TV's Download folder and installs it from there, with no question on the TV.
     * If that is refused the file stays, and KurdCast on the TV finds it and updates itself.
     */
    fun install(ctx: Context, addr: String, onProgress: (Int) -> Unit, done: (Adb.Failed?) -> Unit): Boolean {
        val app = ctx.applicationContext
        return run(done) { send(app, addr, true) { p -> TvClient.ui { onProgress(p) } } }
    }

    /** The same on the caller's own thread; false when ADB is already at work. */
    fun installNow(ctx: Context, addr: String, reopen: Boolean, onProgress: (Int) -> Unit): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        try { send(ctx.applicationContext, addr, reopen, onProgress); Diag.log("adb", "TV updated"); return true } finally { busy.set(false) }
    }

    private fun send(app: Context, addr: String, reopen: Boolean, onProgress: (Int) -> Unit) {
        val abis = open(app, addr) { }.use { a ->
            allow(a)
            a.shell("mkdir -p /sdcard/Download; getprop ro.product.cpu.abilist; getprop ro.product.cpu.abi").split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        val apk = (SelfUpdate.forTv(app, abis) ?: throw Adb.Failed("abi", abis.joinToString())).file
        fun push(path: String) = open(app, addr) { }.use { a -> apk.inputStream().use { i -> a.push(i, apk.length(), path, onProgress) } }
        val tmp = "/data/local/tmp/kurdcast.apk"
        val file = "/sdcard/Download/KurdCast-update"
        // ".part" until it is installed, so that the TV does not start on it at the same time
        val inDownload = try { push("$file.part"); true } catch (e: Adb.Failed) { Diag.log("adb", "Download: ${e.message}"); push(tmp); false }
        open(app, addr) { }.use { a ->
            val copy = if (inDownload) "cp $file.part $tmp && " else ""
            val keep = if (inDownload) "; mv -f $file.part $file.apk" else ""
            val r = a.shell("${copy}pm install -r $tmp; rm -f $tmp$keep", 240_000)
            if (!r.contains("Success")) throw Adb.Failed("install", r.trim().takeLast(200))
            allow(a)
            if (reopen) a.shell(START)
        }
    }
}
