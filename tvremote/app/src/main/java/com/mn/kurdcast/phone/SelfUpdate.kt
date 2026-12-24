package com.mn.kurdcast.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.common.Diag
import java.io.File

/** Finds a newer KurdCast among the phone's downloads. Android itself refuses one signed with another key. */
object SelfUpdate {
    class Found(val file: File, val code: Int, val name: String)

    /** Files already looked at (path, size and date) that are not a newer KurdCast. */
    private val skip = HashSet<String>()
    private fun sig(f: File) = "${f.path}|${f.length()}|${f.lastModified()}"

    fun canRead(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else Build.VERSION.SDK_INT < 23 || ctx.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** The newest version in Downloads and its folders; of two with the same version the bigger, which fits every TV. Slow: not on the main thread. */
    @Synchronized fun find(ctx: Context, again: Boolean): Found? {
        if (again) skip.clear()
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val now = System.currentTimeMillis()
        val found = dir.walkTopDown().maxDepth(2).filter { it.isFile && it.name.endsWith(".apk", true) && sig(it) !in skip }.mapNotNull { f ->
            @Suppress("DEPRECATION")
            val p = try { ctx.packageManager.getPackageArchiveInfo(f.path, 0) } catch (e: Exception) { null }
            @Suppress("DEPRECATION")
            if (p != null && p.packageName == ctx.packageName && p.versionCode > BuildConfig.VERSION_CODE) Found(f, p.versionCode, p.versionName ?: "")
            else { if (now - f.lastModified() > 60_000) skip.add(sig(f)); null } // a fresh one may still be downloading
        }.toList()
        return found.maxWithOrNull(compareBy({ it.code }, { it.file.length() }))?.also { Diag.log("update", "found ${it.file.name} ${it.name}") }
    }

    /** Not offered again until the file changes. */
    @Synchronized fun ignore(f: Found) { skip.add(sig(f.file)) }
}
