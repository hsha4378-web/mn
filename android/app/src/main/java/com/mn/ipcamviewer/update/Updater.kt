package com.mn.ipcamviewer.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/** What updates/latest.txt says (pure Kotlin, unit tested). */
data class UpdateInfo(
    val code: Int,
    val version: String,
    /** ABI ("arm64-v8a", "armeabi-v7a", "x86_64" or "" for any) -> APK address */
    val apks: Map<String, String>,
    val notes: String,
) {
    /** the APK for this phone: its first ABI that has one, else the one for any phone */
    fun apkFor(abis: List<String>): String? = abis.firstNotNullOfOrNull { apks[it] } ?: apks[""]

    companion object {
        /**
         * "code 4", "version 2.2.0", "apk-arm64-v8a https://…", "apk https://…", "notes …" (one line each,
         * lines starting with # are ignored). Only https addresses on GitHub are accepted.
         */
        fun parse(text: String): UpdateInfo? {
            var code = 0
            var version = ""
            val apks = LinkedHashMap<String, String>()
            val notes = StringBuilder()
            for (raw in text.lines()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val key = line.substringBefore(' ')
                val value = line.substringAfter(' ', "").trim()
                when {
                    key == "code" -> code = value.toIntOrNull() ?: return null
                    key == "version" -> version = value
                    key == "notes" -> { if (notes.isNotEmpty()) notes.append('\n'); notes.append(value) }
                    key == "apk" || key.startsWith("apk-") -> if (allowed(value)) apks[key.removePrefix("apk").removePrefix("-")] = value
                }
            }
            if (code <= 0 || version.isEmpty() || apks.isEmpty()) return null
            return UpdateInfo(code, version, apks, notes.toString())
        }

        private fun allowed(u: String) = Regex("^https://(github\\.com|raw\\.githubusercontent\\.com|objects\\.githubusercontent\\.com)/\\S+$").matches(u)
    }
}

/**
 * The app updates itself: at start (at most every 6 hours) and from the menu it reads updates/latest.txt
 * on GitHub. When it names a newer version, the APK is downloaded by the app and the phone's own
 * "install?" page is opened (Android asks once whether this app may install apps). The new APK is
 * signed with the same key, so it installs over this one and every camera and setting stays.
 */
object Updater {
    const val LATEST = "https://raw.githubusercontent.com/hsha4378-web/mn/claude/eager-curie-j6dmtv/android/updates/latest.txt"
    private const val CHECK_EVERY_MS = 6 * 3600_000L
    private val busy = AtomicBoolean(false)

    private fun prefs(c: Context) = c.getSharedPreferences("update", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    fun currentCode(c: Context): Long {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    }

    private fun apkFile(c: Context) = File(File(c.cacheDir, "update").apply { mkdirs() }, "ipcam-update.apk")

    /** called on start: quiet, at most every 6 hours; [manual] from the menu: always, and says "up to date" */
    fun check(a: Activity, manual: Boolean) {
        val now = System.currentTimeMillis()
        if (!manual && now - prefs(a).getLong("checked", 0) < CHECK_EVERY_MS) return
        if (!busy.compareAndSet(false, true)) return
        if (manual) Toast.makeText(a, R.string.update_checking, Toast.LENGTH_SHORT).show()
        Thread {
            val info = runCatching { UpdateInfo.parse(get(LATEST, 8000).toString(Charsets.UTF_8)) }.getOrNull()
            a.runOnUiThread {
                busy.set(false)
                if (a.isFinishing || a.isDestroyed) return@runOnUiThread
                when {
                    info == null -> if (manual) toast(a, a.getString(R.string.update_failed))
                    info.code <= currentCode(a) -> {
                        prefs(a).edit().putLong("checked", now).apply()
                        if (manual) toast(a, a.getString(R.string.update_none, versionName(a)))
                    }
                    else -> {
                        prefs(a).edit().putLong("checked", now).apply()
                        offer(a, info)
                    }
                }
            }
        }.start()
    }

    private fun versionName(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""

    private fun offer(a: Activity, info: UpdateInfo) {
        val apk = info.apkFor(Build.SUPPORTED_ABIS.toList()) ?: return
        val msg = a.getString(R.string.update_text, versionName(a), info.version) +
            (if (info.notes.isNotEmpty()) "\n\n" + info.notes else "")
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.update_available)
            .setMessage(msg)
            .setPositiveButton(R.string.update_now) { _, _ -> download(a, apk, info.code) }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun download(a: Activity, url: String, code: Int) {
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        val text = TextView(a)
        val pad = (24 * a.resources.displayMetrics.density).toInt()
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(bar); addView(text)
        }
        val stop = AtomicBoolean(false)
        val d = MaterialAlertDialogBuilder(a)
            .setTitle(R.string.update_downloading)
            .setView(box)
            .setCancelable(false)
            .setNegativeButton(R.string.cancel) { _, _ -> stop.set(true) }
            .show()
        val f = apkFile(a)
        Thread {
            val ok = runCatching {
                if (!isNewer(a, f, code)) {
                    val part = File(f.path + ".part")
                    fetchTo(url, part, stop) { now, all ->
                        a.runOnUiThread {
                            if (all > 0) bar.progress = (now * 1000 / all).toInt()
                            text.text = "%.1f / %.1f MB".format(now / 1e6, all / 1e6)
                        }
                    }
                    if (!part.renameTo(f)) throw IOException("rename")
                }
                if (!isNewer(a, f, code)) { f.delete(); throw IOException("not a newer version of this app") }
            }.isSuccess
            a.runOnUiThread {
                runCatching { d.dismiss() }
                if (stop.get() || a.isDestroyed) return@runOnUiThread
                if (ok) install(a) else toast(a, a.getString(R.string.update_failed))
            }
        }.start()
    }

    /** a file of this very app, at least [code] and newer than the installed one */
    @Suppress("DEPRECATION")
    private fun isNewer(c: Context, f: File, code: Int = 0): Boolean {
        if (!f.isFile) return false
        val p = c.packageManager.getPackageArchiveInfo(f.path, 0) ?: return false
        val v = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
        return p.packageName == c.packageName && v > currentCode(c) && v >= code
    }

    /**
     * Writes an APK (from a folder or a chosen file) to the update file. Returns its version name when it is
     * a newer version of this app, else null (and the file is removed). Blocking.
     */
    @Suppress("DEPRECATION")
    fun takeApk(c: Context, write: (java.io.OutputStream) -> Unit): String? {
        val f = apkFile(c)
        val part = File(f.path + ".part")
        part.outputStream().use(write)
        if (!part.renameTo(f)) { part.delete(); return null }
        if (!isNewer(c, f)) { f.delete(); return null }
        return c.packageManager.getPackageArchiveInfo(f.path, 0)?.versionName ?: "?"
    }

    /** an APK the user picked (from Files, Telegram downloads...): checked, then installed */
    fun installFromUri(a: Activity, uri: Uri) {
        Thread {
            val v = runCatching { takeApk(a) { out -> a.contentResolver.openInputStream(uri)!!.use { it.copyTo(out) } } }.getOrNull()
            a.runOnUiThread {
                if (a.isDestroyed) return@runOnUiThread
                if (v != null) install(a) else toast(a, a.getString(R.string.update_not_newer))
            }
        }.start()
    }

    /** an APK downloaded earlier but not installed (e.g. the user first had to allow installing) */
    fun pendingInstall(a: Activity) {
        val f = apkFile(a)
        if (!f.isFile) return
        if (isNewer(a, f)) {
            if (prefs(a).getBoolean("waiting_permission", false)) install(a)
        } else f.delete() // installed already, or not usable
    }

    fun install(a: Activity) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            prefs(a).edit().putBoolean("waiting_permission", true).apply()
            MaterialAlertDialogBuilder(a)
                .setTitle(R.string.update_available)
                .setMessage(R.string.update_allow_install)
                .setPositiveButton(R.string.update_open_settings) { _, _ ->
                    runCatching {
                        a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName)))
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }
        prefs(a).edit().putBoolean("waiting_permission", false).apply()
        try {
            val uri = FileProvider.getUriForFile(a, a.packageName + ".apk", apkFile(a))
            a.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            toast(a, a.getString(R.string.update_failed))
        }
    }

    private fun toast(a: Activity, s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()

    // ------------------------------------------------------------------ HTTP (follows GitHub's redirects)
    private fun open(url: String, timeoutMs: Int): HttpURLConnection {
        var u = url
        repeat(6) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = timeoutMs
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Cache-Control", "no-cache")
            val code = c.responseCode
            if (code in 301..308) {
                val next = c.getHeaderField("Location") ?: throw IOException("redirect")
                c.disconnect()
                u = URL(URL(u), next).toString()
                if (!u.startsWith("https://")) throw IOException("not https")
                return@repeat
            }
            if (code != 200) { c.disconnect(); throw IOException("HTTP $code") }
            return c
        }
        throw IOException("too many redirects")
    }

    private fun get(url: String, timeoutMs: Int): ByteArray {
        val c = open(url, timeoutMs)
        try { return c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }

    private fun fetchTo(url: String, to: File, stop: AtomicBoolean, progress: (Long, Long) -> Unit) {
        val c = open(url, 15_000)
        try {
            val all = c.contentLengthLong
            var now = 0L
            var shown = 0L
            c.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (stop.get()) throw IOException("cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        now += n
                        val t = System.currentTimeMillis()
                        if (t - shown > 200) { shown = t; progress(now, all) }
                    }
                }
            }
            progress(now, all)
            if (all > 0 && now != all) throw IOException("incomplete")
        } finally { c.disconnect() }
    }
}
