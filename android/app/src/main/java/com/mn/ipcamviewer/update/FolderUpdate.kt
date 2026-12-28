package com.mn.ipcamviewer.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R

/**
 * Updates from a folder on the phone: the user chooses a folder once (e.g. Download/IPCam); the app looks
 * there at every start for an APK of itself that is newer than the installed one and offers it. The same
 * folder receives the log file (ipcam-log.txt) so it can be found in the phone's Files app.
 * Android lets an app reach such a folder only through the folder the user chose (no storage permission).
 */
object FolderUpdate {
    private fun prefs(c: Context) = c.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun folder(c: Context): Uri? = prefs(c).getString("folder", null)?.let(Uri::parse)
        ?.takeIf { u -> c.contentResolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission } }

    /** the folder the user chose (result of ACTION_OPEN_DOCUMENT_TREE) */
    fun setFolder(c: Context, tree: Uri) {
        runCatching {
            c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        prefs(c).edit().putString("folder", tree.toString()).remove("checked_files").apply()
    }

    private data class Doc(val id: String, val name: String, val size: Long, val modified: Long, val mime: String)

    private fun children(c: Context, tree: Uri): List<Doc> {
        val parent = DocumentsContract.getTreeDocumentId(tree)
        val q = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val out = ArrayList<Doc>()
        c.contentResolver.query(q, cols, null, null, null)?.use { cur ->
            while (cur.moveToNext()) out += Doc(
                cur.getString(0), cur.getString(1) ?: "", if (cur.isNull(2)) 0 else cur.getLong(2),
                if (cur.isNull(3)) 0 else cur.getLong(3), cur.getString(4) ?: "",
            )
        }
        return out
    }

    /**
     * Looks in the folder for a newer APK of this app (blocking: call off the UI thread). A newer one is
     * copied to the updater's file and its version name is returned. Files already checked are skipped.
     */
    fun findNewer(c: Context): String? {
        val tree = folder(c) ?: return null
        val checked = prefs(c).getStringSet("checked_files", emptySet())!!.toMutableSet()
        val apks = runCatching { children(c, tree) }.getOrDefault(emptyList())
            .filter { it.name.endsWith(".apk", true) || it.mime == "application/vnd.android.package-archive" }
            .sortedByDescending { it.modified }
        for (d in apks) {
            val key = "${d.id}|${d.size}|${d.modified}"
            if (key in checked) continue
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, d.id)
            val version = runCatching { Updater.takeApk(c) { out -> c.contentResolver.openInputStream(uri)!!.use { it.copyTo(out) } } }.getOrNull()
            if (version != null) return version
            checked += key // older, or not this app: not opened again
        }
        prefs(c).edit().putStringSet("checked_files", checked).apply()
        return null
    }

    /** at start: offer an update found in the folder */
    fun checkAtStart(a: Activity) {
        if (folder(a) == null) return
        Thread {
            val v = findNewer(a) ?: return@Thread
            a.runOnUiThread {
                if (a.isFinishing || a.isDestroyed) return@runOnUiThread
                MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.update_available)
                    .setMessage(a.getString(R.string.update_in_folder, v))
                    .setPositiveButton(R.string.update_install) { _, _ -> Updater.install(a) }
                    .setNegativeButton(R.string.update_later, null)
                    .show()
            }
        }.start()
    }

    /** writes (or replaces) a text file in the folder; false when there is no folder or it failed */
    fun writeText(c: Context, name: String, text: String): Boolean {
        val tree = folder(c) ?: return false
        return runCatching {
            val existing = children(c, tree).firstOrNull { it.name == name }
            val uri = existing?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it.id) }
                ?: DocumentsContract.createDocument(
                    c.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
                    "text/plain", name,
                )
                ?: return false
            c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            true
        }.getOrDefault(false)
    }
}
