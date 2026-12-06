package com.mn.milk

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Keeps the app's data in its private storage and mirrors it, after every change,
 * into a folder of its own on the phone: Documents/MilkTracker.
 *  - milk-data.json        always the newest copy
 *  - milk-YYYY-MM-DD.json  one copy per day, the newest [KEEP_DAILY] are kept
 * Nothing leaves the phone.
 */
class Store(private val ctx: Context) {

    private val file = File(ctx.filesDir, "data.json")
    private val prefs = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val exec = Executors.newSingleThreadScheduledExecutor()
    private var pending: ScheduledFuture<*>? = null

    @Synchronized
    fun load(): String = if (file.exists()) file.readText() else ""

    @Synchronized
    fun save(json: String) {
        val tmp = File(ctx.filesDir, "data.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            file.writeText(json)
            tmp.delete()
        }
        // many saves in a row become one backup a few seconds later
        pending?.cancel(false)
        pending = exec.schedule({ backupNow() }, 3, TimeUnit.SECONDS)
    }

    /** Write any pending backup right away (used when the app goes to the background). */
    fun flush() {
        val p = pending ?: return
        if (p.cancel(false)) exec.execute { backupNow() }
    }

    /** Returns true when both backup files were written. */
    @Synchronized
    fun backupNow(): Boolean {
        val json = load()
        if (json.isEmpty()) return false
        return try {
            write(LATEST, json)
            write("milk-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json", json)
            prune()
            prefs.edit().putLong("last", System.currentTimeMillis()).putString("err", "").apply()
            true
        } catch (e: Exception) {
            prefs.edit().putString("err", e.message ?: e.javaClass.simpleName).apply()
            false
        }
    }

    fun info(): String = JSONObject()
        .put("path", "Documents/$FOLDER")
        .put("last", prefs.getLong("last", 0))
        .put("err", prefs.getString("err", ""))
        .toString()

    // ---- folder access ----

    private val relPath = Environment.DIRECTORY_DOCUMENTS + "/" + FOLDER + "/"

    private fun legacyDir(): File {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), FOLDER)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("cannot create $dir")
        return dir
    }

    private fun write(name: String, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val f = File(legacyDir(), name)
            val tmp = File(f.parentFile, "$name.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) { f.writeBytes(bytes); tmp.delete() }
            return
        }
        val cr = ctx.contentResolver
        val col = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        var uri: Uri? = cr.query(
            col, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
            arrayOf(relPath, name), null
        )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(col, c.getLong(0)) else null }
        if (uri == null) {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            }
            uri = cr.insert(col, v) ?: throw IOException("cannot create $name")
        }
        (cr.openOutputStream(uri, "wt") ?: throw IOException("cannot open $name")).use { it.write(bytes) }
    }

    private fun prune() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            legacyDir().listFiles { f -> DAILY.matches(f.name) }
                ?.sortedByDescending { it.name }?.drop(KEEP_DAILY)?.forEach { it.delete() }
            return
        }
        val cr = ctx.contentResolver
        val col = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val old = mutableListOf<Uri>()
        cr.query(
            col, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH}=?", arrayOf(relPath),
            "${MediaStore.MediaColumns.DISPLAY_NAME} DESC"
        )?.use { c ->
            var kept = 0
            while (c.moveToNext()) {
                if (!DAILY.matches(c.getString(1) ?: "")) continue
                if (++kept > KEEP_DAILY) old.add(ContentUris.withAppendedId(col, c.getLong(0)))
            }
        }
        old.forEach { runCatching { cr.delete(it, null, null) } }
    }

    companion object {
        const val FOLDER = "MilkTracker"
        const val LATEST = "milk-data.json"
        const val KEEP_DAILY = 60
        private val DAILY = Regex("""milk-\d{4}-\d{2}-\d{2}\.json""")
    }
}
