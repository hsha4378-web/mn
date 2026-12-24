package com.mn.kurdcast.tv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.mn.kurdcast.common.Diag
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updating KurdCast on the TV from the phone: the phone serves its own APK, the TV downloads it
 * and installs it. Android asks once on the TV screen to confirm (press OK on the phone's remote).
 */
object Updater {
    /** Shown to the phone in the status: state = download | install | confirm | done | error. */
    @Volatile var state: JSONObject? = null
    @Volatile private var busy = false

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** Opens the TV's "install unknown apps" setting for KurdCast (allowed once). */
    fun openInstallSetting(ctx: Context) {
        val i = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
        else Intent(Settings.ACTION_SECURITY_SETTINGS)
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (x: Exception) { } }
    }

    /** Started with the app closed: Android would not let a question appear, so the user gets a notification. */
    @Volatile var background = false
    @Volatile var backgroundName = ""
    /** The phone, while it updates itself. */
    @Volatile var onState: ((JSONObject) -> Unit)? = null

    private fun set(s: String, extra: (JSONObject) -> Unit = {}) {
        val o = JSONObject().put("state", s).also(extra)
        state = o
        onState?.invoke(o)
        TvHub.onChanged?.invoke()
    }

    fun start(ctx: Context, url: String, version: Int): JSONObject {
        val app = ctx.applicationContext
        if (busy) return JSONObject().put("ok", false).put("err", "busy")
        if (!canInstall(app)) {
            openInstallSetting(app)
            return JSONObject().put("ok", false).put("err", "install_perm")
        }
        busy = true
        comeBack(app)
        set("download") { it.put("pct", 0).put("ver", version) }
        Thread {
            try {
                val f = File(app.cacheDir, "update.apk")
                download(url, f)
                set("install")
                install(app, f)
                set("confirm")
            } catch (e: Exception) {
                Diag.log("update", "failed: $e")
                set("error") { it.put("msg", e.javaClass.simpleName + ": " + (e.message ?: "")) }
                busy = false
            }
        }.start()
        return JSONObject().put("ok", true)
    }

    /** KurdCast was on the TV's screen when the update began: the new version shows itself again (see BootReceiver). */
    private fun comeBack(ctx: Context) { com.mn.kurdcast.Prefs(ctx).sp.edit().putBoolean("tv_back", TvHub.screen != null).commit() }

    /** The TV: a newer version in its Download folder installs itself, but never over a film or a channel. */
    fun scanDownloads(ctx: Context) {
        val s = TvHub.screen
        if (busy || !canInstall(ctx) || !com.mn.kurdcast.phone.SelfUpdate.canRead(ctx) || s != null && s.screenKind != com.mn.kurdcast.common.Protocol.SCREEN_HOME) return
        val f = com.mn.kurdcast.phone.SelfUpdate.find(ctx, false) ?: return
        com.mn.kurdcast.phone.SelfUpdate.ignore(f) // one try for each file
        comeBack(ctx)
        startFile(ctx, f.file)
    }

    /** Installs an APK that is already on this device (the phone's own update). */
    fun startFile(ctx: Context, f: File): Boolean {
        if (busy && state?.optString("state") != "confirm") return false // a question left unanswered may be asked again
        busy = true
        val app = ctx.applicationContext
        set("install")
        Thread {
            try { install(app, f) } catch (e: Exception) {
                Diag.log("update", "failed: $e")
                busy = false
                set("error") { it.put("msg", e.message ?: e.javaClass.simpleName) }
            }
        }.start()
        return true
    }

    private fun download(url: String, f: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 30000
        val total = c.contentLengthLong
        var done = 0L; var lastPct = -1
        c.inputStream.use { input ->
            f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    val pct = if (total > 0) (done * 100 / total).toInt() else -1
                    if (pct != lastPct && pct % 5 == 0) { lastPct = pct; set("download") { it.put("pct", pct) } }
                }
            }
        }
        if (total > 0 && done != total) throw java.io.IOException("download incomplete")
        Diag.log("update", "downloaded ${done / 1024} KB")
    }

    private fun install(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { input -> s.openWrite("kurdcast.apk", 0, f.length()).use { out -> input.copyTo(out); s.fsync(out) } }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val cb = PendingIntent.getBroadcast(ctx, 9, Intent(ctx, UpdateReceiver::class.java).setAction("com.mn.kurdcast.UPDATE"), flags)
            s.commit(cb.intentSender)
        }
    }

    /** Answers from the installer. */
    fun onResult(ctx: Context, intent: Intent) {
        when (val st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android shows "Update this app?" on the TV: the user presses OK (also from the phone's remote)
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                set("confirm")
                if (background) {
                    background = false; busy = false; state = null
                    val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                    try { ctx.packageManager.packageInstaller.abandonSession(id) } catch (e: Exception) { }
                    com.mn.kurdcast.phone.RemoteNotifier.newVersion(ctx, backgroundName)
                    return
                }
                if (confirm != null) try { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { Diag.log("update", "confirm: $e") }
            }
            PackageInstaller.STATUS_SUCCESS -> { busy = false; set("done"); Diag.log("update", "installed") }
            else -> {
                busy = false
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Diag.log("update", "status $st $msg")
                set("error") { it.put("code", st).put("msg", msg) }
            }
        }
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onResult(context, intent)
}
