package com.mn.kurdcast.common

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Where new versions of KurdCast are published: a small JSON with one APK for each kind of processor.
 * {"ver":11,"name":"2.8","apks":{"arm64-v8a":{"url":"kurdcast-2.8-arm64-v8a.apk","size":1,"sha256":"…"}}}
 * "phone" has the APKs made for phones; "apks" the ones for TV boxes (versions before 2.11 read only these).
 * The checksum catches a broken download; Android itself refuses an APK signed with another key.
 */
class UpdateFeed private constructor(val ver: Int, val name: String, private val apks: Map<String, Apk>, private val phone: Map<String, Apk>) {
    class Apk(val url: String, val size: Long, val sha256: String)

    /** The first of the device's processor kinds, best first, that has an APK. */
    fun pick(abis: List<String>): Apk? = abis.firstNotNullOfOrNull { apks[it] }
    fun pickPhone(abis: List<String>): Apk? = abis.firstNotNullOfOrNull { phone[it] }

    companion object {
        /** The repository's working branch, and its default branch in case the work has been merged. */
        private val PLACES = listOf("claude/ecstatic-franklin-0jclcf", "HEAD").map { "https://raw.githubusercontent.com/hsha4378-web/mn/$it/tvremote/update/latest.json" }
        private const val MAX_SIZE = 300L * 1024 * 1024

        /** File names in it are next to the JSON itself, at [base]. */
        fun parse(text: String, base: String = ""): UpdateFeed? = try {
            val o = JSONObject(text)
            fun read(a: JSONObject) = a.keys().asSequence().associateWith { k ->
                a.getJSONObject(k).let { Apk(it.getString("url").let { u -> if ("://" in u) u else base + u }, it.getLong("size"), it.getString("sha256").lowercase()) }
            }.filterValues { it.url.startsWith("https://") && it.size in 1..MAX_SIZE && it.sha256.length == 64 }
            val m = read(o.getJSONObject("apks"))
            if (o.getInt("ver") > 0 && m.isNotEmpty()) UpdateFeed(o.getInt("ver"), o.optString("name"), m, o.optJSONObject("phone")?.let { read(it) } ?: emptyMap()) else null
        } catch (e: org.json.JSONException) { null }

        /** Null when there is no internet or nothing is published. Not on the main thread. */
        fun fetch(): UpdateFeed? = PLACES.firstNotNullOfOrNull { fetch(it) }

        private fun fetch(url: String): UpdateFeed? = try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000; c.useCaches = false
            if (c.responseCode == 200) parse(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }, url.substringBeforeLast('/') + "/")
            else { Diag.log("update", "feed: HTTP ${c.responseCode}"); null }
        } catch (e: IOException) { Diag.log("update", "feed: ${e.javaClass.simpleName}"); null }

        fun sha256(f: File): String {
            val d = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }
            return d.digest().joinToString("") { "%02x".format(it) }
        }

        /** Downloads into [dir], or returns the copy already there. Older downloads are removed. */
        @Synchronized fun download(a: Apk, dir: File, onProgress: (Int) -> Unit = {}): File {
            dir.mkdirs()
            val f = File(dir, a.sha256.take(16) + ".apk")
            if (f.exists() && f.length() == a.size && sha256(f) == a.sha256) return f
            val day = System.currentTimeMillis() - 24 * 3600_000L
            dir.listFiles()?.forEach { if (it == f || it.name.endsWith(".part") || it.lastModified() < day) it.delete() }
            val part = File(dir, f.name + ".part")
            val c = URL(a.url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 30_000
            try {
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                var done = 0L; var last = -1
                c.inputStream.use { i -> part.outputStream().use { o ->
                    val b = ByteArray(64 * 1024)
                    while (true) {
                        val n = i.read(b); if (n < 0) break
                        o.write(b, 0, n); done += n
                        if (done > a.size) throw IOException("bigger than published")
                        val p = (done * 100 / a.size).toInt()
                        if (p != last) { last = p; onProgress(p) }
                    }
                } }
                if (done != a.size || sha256(part) != a.sha256) throw IOException("download incomplete")
                if (!part.renameTo(f)) throw IOException("rename")
                return f
            } finally { part.delete(); c.disconnect() }
        }
    }
}
