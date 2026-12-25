package com.mn.kurdcast.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.UpdateFeed
import java.io.File

/** Finds a newer KurdCast: published on the internet, or a file in this device's Download folder (phone and TV). Android itself refuses one signed with another key. */
object SelfUpdate {
    /** Versions the user refused or Android would not install; tried again after the app restarts. */
    val declined: MutableSet<Int> = java.util.Collections.synchronizedSet(HashSet())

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
            val p = try { ctx.packageManager.getPackageArchiveInfo(f.path, PackageManager.GET_SERVICES) } catch (e: Exception) { null }
            @Suppress("DEPRECATION")
            if (p != null && p.packageName == ctx.packageName && p.versionCode > BuildConfig.VERSION_CODE && forTvBox(p) == (com.mn.kurdcast.Prefs(ctx).role == "tv")) Found(f, p.versionCode, p.versionName ?: "")
            else { if (now - f.lastModified() > 60_000) skip.add(sig(f)); null } // a fresh one may still be downloading
        }.toList()
        return found.maxWithOrNull(compareBy({ it.code }, { it.file.length() }))?.also { Diag.log("update", "found ${it.file.name} ${it.name}") }
    }

    /** Only the TV's APK has the accessibility service. */
    private fun forTvBox(p: android.content.pm.PackageInfo) = p.services.orEmpty().any { it.name.endsWith(".KcAccessibilityService") }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates")

    /** A newer version from the internet, downloaded for this phone; null when there is none. Not on the main thread. */
    fun online(ctx: Context, onProgress: (Int) -> Unit = {}): Found? {
        val feed = UpdateFeed.fetch() ?: return null
        if (feed.ver <= BuildConfig.VERSION_CODE) return null
        val a = Build.SUPPORTED_ABIS.toList().let { feed.pickPhone(it) } ?: return null
        val f = UpdateFeed.download(a, dir(ctx), onProgress)
        Diag.log("update", "downloaded ${feed.name}")
        return Found(f, feed.ver, feed.name)
    }

    /** The APK for a TV with these processor kinds: the published one, or this device's own when it is the TV's kind and fits. */
    fun forTv(ctx: Context, abis: List<String>): Found? {
        val feed = UpdateFeed.fetch()
        if (feed != null && feed.ver >= BuildConfig.VERSION_CODE) feed.pick(abis)?.let {
            try { return Found(UpdateFeed.download(it, dir(ctx)), feed.ver, feed.name) } catch (e: Exception) { Diag.log("update", "for TV: $e") }
        }
        if (BuildConfig.FLAVOR != "tv") return null
        val own = File(ctx.applicationInfo.sourceDir)
        return if (abisOf(own).any { it in abis }) Found(own, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME) else null
    }

    fun abisOf(apk: File): Set<String> = try {
        java.util.zip.ZipFile(apk).use { z -> z.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") }.map { it.split('/')[1] }.toSet() }
    } catch (e: Exception) { emptySet() }

    /** Not offered again until the file changes. */
    @Synchronized fun ignore(f: Found) { skip.add(sig(f.file)) }
}
