package com.mn.ipcamviewer.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import com.mn.ipcamviewer.net.NetLog
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's log book, always on:
 * - everything the app logs (also libVLC, MediaPipe and Android's own lines about the app) is written by
 *   logcat into files/logs/logcat.txt, 4 files of 1 MB that rotate;
 * - a Java crash is written to crash-java.txt before the app closes;
 * - at the next start Android is asked why the app ended last time (Android 11+): a native crash
 *   (e.g. inside the video decoder), "not responding", killed for memory... is saved as a report.
 * Passwords are masked in everything that is shared.
 */
object LogBook {
    private const val TAG = "IPCamLog"
    private var dir: File? = null
    private var logcat: Process? = null

    private fun stamp(t: Long = System.currentTimeMillis()) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(t))

    fun dir(c: Context): File = dir ?: File(c.filesDir, "logs").apply { mkdirs() }.also { dir = it }

    fun init(c: Context) {
        val d = dir(c)
        // 1) Java crashes: saved, then Android's own handler closes the app as before
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                File(d, "crash-java.txt").appendText("=== ${stamp()} crash in thread \"${t.name}\"\n$sw\n")
                Log.e(TAG, "crash in ${t.name}", e)
                // straight into Download/IPCamViewer: readable even when the app cannot open any more
                toDownloads(c, NetLog.mask("CRASH ${stamp()} in thread \"${t.name}\"\n$sw\n\n--- last log lines ---\n" + tail(c, 600)))
            }
            previous?.uncaughtException(t, e)
        }
        // 2) every log line of this app into rotating files (an app reads only its own lines)
        runCatching {
            logcat = ProcessBuilder(
                "logcat", "-v", "threadtime", "-f", File(d, "logcat.txt").path, "-r", "1024", "-n", "4",
            ).redirectErrorStream(true).start()
        }.onFailure { Log.w(TAG, "logcat writer not started: $it") }
        // the reason the app ended last time (also a native crash), found before any screen opens
        pendingReport = runCatching { lastCrash(c) }.getOrNull()
        Thread {
            runCatching { toDownloads(c, (pendingReport?.let { "$it\n\n" } ?: "") + fullLog(c, 3000)) }
        }.start()
        Log.i(TAG, "=== app start ${version(c)} Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) ${Build.MANUFACTURER} ${Build.MODEL} ${Build.SUPPORTED_ABIS.joinToString(",")}")
    }

    /** report of a crash found at this start (read by the main screen), or null */
    @Volatile var pendingReport: String? = null

    const val DOWNLOAD_FOLDER = "IPCamViewer"
    const val DOWNLOAD_NAME = "ipcam-log.txt"

    /**
     * Writes Download/IPCamViewer/ipcam-log.txt (replaced each time). Android 10+: through MediaStore, no
     * permission needed; Android 9: needs the storage permission, else the app's own folder is used.
     */
    fun toDownloads(c: Context, text: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            val cr = c.contentResolver
            val coll = android.provider.MediaStore.Downloads.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val rel = android.os.Environment.DIRECTORY_DOWNLOADS + "/" + DOWNLOAD_FOLDER + "/"
            var uri: android.net.Uri? = null
            cr.query(
                coll, arrayOf(android.provider.MediaStore.MediaColumns._ID),
                "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${android.provider.MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(DOWNLOAD_NAME, rel), null,
            )?.use { cur -> if (cur.moveToFirst()) uri = android.content.ContentUris.withAppendedId(coll, cur.getLong(0)) }
            if (uri == null) {
                val v = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, DOWNLOAD_NAME)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, rel)
                }
                uri = cr.insert(coll, v)
            }
            cr.openOutputStream(uri ?: return@runCatching false, "wt")!!.use { it.write(text.toByteArray()) }
            true
        } else {
            @Suppress("DEPRECATION")
            val pub = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_FOLDER)
            val dirOut = if (pub.mkdirs() || pub.isDirectory) pub else File(c.getExternalFilesDir(null), "logs").apply { mkdirs() }
            File(dirOut, DOWNLOAD_NAME).writeText(text)
            true
        }
    }.getOrElse { Log.w(TAG, "log not written to Download: $it"); false }

    /** a line of the app's own into the log book */
    fun note(msg: String) = Log.i(TAG, NetLog.mask(msg))

    private fun version(c: Context) = runCatching {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        "v${p.versionName} (${if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else 0})"
    }.getOrDefault("")

    /**
     * Why the app ended last time, when it was a crash, "not responding" or a kill by Android, as a report
     * (saved in the log folder), or null. Each ending is reported once.
     */
    fun lastCrash(c: Context): String? {
        val d = dir(c)
        val prefs = c.getSharedPreferences("logbook", Context.MODE_PRIVATE)
        val reports = mutableListOf<String>()
        // Java crash written by the handler
        val java = File(d, "crash-java.txt")
        if (java.isFile && java.length() > 0) {
            reports += java.readText().takeLast(20_000)
            java.renameTo(File(d, "crash-java-${System.currentTimeMillis()}.txt"))
        }
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            val am = c.getSystemService(ActivityManager::class.java)
            val seen = prefs.getLong("exit_seen", 0)
            val exits = am.getHistoricalProcessExitReasons(c.packageName, 0, 10).filter { it.timestamp > seen }
            exits.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong("exit_seen", it).apply() }
            // the first start after installing has no "seen" yet: old endings are not news
            if (seen > 0) for (e in exits.sortedBy { it.timestamp }) exitReport(e)?.let { reports += it }
            else if (exits.isEmpty()) prefs.edit().putLong("exit_seen", 1).apply()
        }.onFailure { Log.w(TAG, "exit reasons: $it") }
        if (reports.isEmpty()) return null
        val text = "IP Camera Viewer ${version(c)} — ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\n" +
            reports.joinToString("\n\n") + "\n\n--- last log lines before it ---\n" + tail(c, 400)
        val masked = NetLog.mask(text)
        File(d, "crash-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt").writeText(masked)
        // keep the 10 newest reports
        d.listFiles { f -> f.name.matches(Regex("crash-\\d{8}-\\d{6}\\.txt")) }?.sortedByDescending { it.name }?.drop(10)?.forEach { it.delete() }
        return masked
    }

    private fun exitReport(e: ApplicationExitInfo): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val name = when (e.reason) {
            ApplicationExitInfo.REASON_CRASH -> "CRASH (Java)"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH (native code: video decoder / AI library)"
            ApplicationExitInfo.REASON_ANR -> "NOT RESPONDING (ANR)"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "KILLED: low memory"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "KILLED: too much CPU / resources"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "START FAILED"
            ApplicationExitInfo.REASON_SIGNALED -> "KILLED by signal ${e.status}"
            else -> return null // closed by the user, by an update, or normally
        }
        val sb = StringBuilder("=== ${stamp(e.timestamp)} $name\n")
        if (!e.description.isNullOrEmpty()) sb.append("description: ").append(e.description).append('\n')
        sb.append("memory: pss ${e.pss / 1024} MB, rss ${e.rss / 1024} MB\n")
        runCatching {
            e.traceInputStream?.use { s ->
                val bytes = s.readBytes()
                // ANR traces are text; native crashes (Android 12+) are a binary tombstone: its readable parts
                // (signal, backtrace with library and function names) are kept
                val text = if (e.reason == ApplicationExitInfo.REASON_ANR) String(bytes, Charsets.UTF_8) else readable(bytes)
                sb.append(text.take(60_000)).append('\n')
            }
        }
        return sb.toString()
    }

    /** printable runs of at least 4 characters of a binary file, one per line */
    fun readable(b: ByteArray): String {
        val out = StringBuilder()
        val run = StringBuilder()
        for (x in b) {
            val ch = x.toInt() and 0xFF
            if (ch in 0x20..0x7E || ch == 0x09) run.append(ch.toChar())
            else {
                if (run.length >= 4) out.append(run).append('\n')
                run.setLength(0)
            }
        }
        if (run.length >= 4) out.append(run).append('\n')
        return out.toString()
    }

    /** the last [lines] lines of the log files */
    fun tail(c: Context, lines: Int): String {
        val d = dir(c)
        val files = listOf("logcat.txt.4", "logcat.txt.3", "logcat.txt.2", "logcat.txt.1", "logcat.txt").map { File(d, it) }.filter { it.isFile }
        val all = ArrayDeque<String>()
        for (f in files) runCatching { f.forEachLine { all.addLast(it); if (all.size > lines) all.removeFirst() } }
        return all.joinToString("\n")
    }

    /** everything, for sharing or saving: device, crash reports, the whole log (passwords masked) */
    fun fullLog(c: Context, lines: Int = 20_000): String {
        val d = dir(c)
        val sb = StringBuilder("IP Camera Viewer ${version(c)} — ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.joinToString(",")}\nsaved ${stamp()}\n\n")
        val crashes = d.listFiles { f -> f.name.startsWith("crash-") }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (crashes.isEmpty()) sb.append("No crash recorded.\n")
        for (f in crashes.take(5)) sb.append("##### ").append(f.name).append('\n').append(runCatching { f.readText().take(80_000) }.getOrDefault("")).append("\n\n")
        sb.append("##### log\n").append(tail(c, lines))
        return NetLog.mask(sb.toString())
    }

    /** the full log as a file in the cache (for the share sheet) */
    fun exportFile(c: Context): File {
        val f = File(File(c.cacheDir, "logs").apply { mkdirs() }, "ipcam-log.txt")
        f.writeText(fullLog(c))
        return f
    }
}
