package com.mn.notes.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup is a .zip with notes.json and an images/ folder. */
object Backup {
    private const val PREFIX = "MyNotes-backup-"

    @Synchronized
    fun export(c: Context, out: OutputStream) {
        val notes = Db.all()
        ZipOutputStream(out.buffered()).use { z ->
            val json = JSONObject().put("app", "com.mn.notes").put("version", 1)
                .put("exported", System.currentTimeMillis())
                .put("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } })
            z.putNextEntry(ZipEntry("notes.json"))
            z.write(json.toString().toByteArray())
            z.closeEntry()
            notes.flatMap { it.images }.distinct().forEach { name ->
                val f = Images.file(c, name)
                if (f.exists()) {
                    z.putNextEntry(ZipEntry("images/$name"))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            notes.flatMap { it.audio }.distinct().forEach { name ->
                val f = Audio.file(c, name)
                if (f.exists()) {
                    z.putNextEntry(ZipEntry("audio/$name"))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
        }
    }

    /** Merges a backup into the app. Returns the number of notes added or updated, or -1 if not a backup. */
    @Synchronized
    fun import(c: Context, input: InputStream): Int {
        var json: String? = null
        ZipInputStream(input.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                if (e.name == "notes.json") {
                    json = z.readBytes().toString(Charsets.UTF_8)
                } else if (e.name.startsWith("images/")) {
                    val name = e.name.removePrefix("images/")
                    if (Images.isValidName(name)) {
                        val f = Images.file(c, name)
                        if (!f.exists()) f.outputStream().use { z.copyTo(it) }
                    }
                } else if (e.name.startsWith("audio/")) {
                    val name = e.name.removePrefix("audio/")
                    if (Images.isValidName(name)) {
                        val f = Audio.file(c, name)
                        if (!f.exists()) f.outputStream().use { z.copyTo(it) }
                    }
                }
            }
        }
        val root = try { JSONObject(json ?: return -1) } catch (e: Exception) { return -1 }
        val arr = root.optJSONArray("notes") ?: return -1
        var count = 0
        for (i in 0 until arr.length()) {
            val n = Note.fromJson(arr.getJSONObject(i))
            n.images = n.images.filter { Images.isValidName(it) }.toMutableList()
            n.audio = n.audio.filter { Images.isValidName(it) }.toMutableList()
            val existing = Db.byUid(n.uid)
            if (existing == null) {
                Db.save(n, touch = false); count++
            } else if (n.updated > existing.updated) {
                n.id = existing.id; Db.save(n, touch = false); count++
            }
        }
        Reminders.rescheduleAll(c)
        return count
    }

    /** Writes today's backup into the folder chosen in settings, if anything changed. */
    fun autoBackup(c: Context, force: Boolean = false): Boolean {
        val tree = Prefs.backupTree
        if (tree.isEmpty()) return false
        if (!force && Prefs.lastChange <= Prefs.lastAutoBackup) return true
        return try {
            val dir = DocumentFile.fromTreeUri(c, Uri.parse(tree)) ?: return false
            if (!dir.canWrite()) return false
            val name = PREFIX + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".zip"
            val f = dir.findFile(name) ?: dir.createFile("application/zip", name) ?: return false
            val started = System.currentTimeMillis()
            val out = try { c.contentResolver.openOutputStream(f.uri, "wt") } catch (e: Exception) {
                c.contentResolver.openOutputStream(f.uri, "w")
            } ?: return false
            out.use { export(c, it) }
            Prefs.lastAutoBackup = started
            dir.listFiles().filter { it.name?.startsWith(PREFIX) == true }
                .sortedByDescending { it.name }.drop(10).forEach { it.delete() }
            true
        } catch (e: Exception) { false }
    }

    fun folderName(c: Context): String {
        val tree = Prefs.backupTree
        if (tree.isEmpty()) return ""
        return try { DocumentFile.fromTreeUri(c, Uri.parse(tree))?.name ?: tree } catch (e: Exception) { tree }
    }
}
