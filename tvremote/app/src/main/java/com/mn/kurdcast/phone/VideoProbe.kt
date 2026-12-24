package com.mn.kurdcast.phone

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.common.VideoInfo
import com.mn.kurdcast.common.VideoInfo.Result
import com.mn.kurdcast.common.VideoInfo.State
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Looks into the videos found on a page, from the phone: quality, length, size, and whether the link works. */
object VideoProbe {
    private val pool = Executors.newFixedThreadPool(3) { r -> Thread(r, "probe").apply { isDaemon = true } }
    private val media = Executors.newCachedThreadPool { r -> Thread(r, "probe-media").apply { isDaemon = true } }
    private val results = ConcurrentHashMap<String, Result>()
    private val waiting = ConcurrentHashMap.newKeySet<String>()

    fun result(f: VideoInfo.Found): Result? = results[f.url]

    /** Checks [f] once; [done] runs on the main thread. */
    fun check(ctx: Context, f: VideoInfo.Found, headers: Map<String, String>, done: () -> Unit) {
        if (results.containsKey(f.url) || !waiting.add(f.url)) return
        val app = ctx.applicationContext
        pool.execute {
            val r = try { look(app, f.url, headers) } catch (e: Exception) { Diag.log("probe", e.javaClass.simpleName); Result(State.UNKNOWN) }
            if (results.size > 300) results.clear()
            results[f.url] = r
            waiting.remove(f.url)
            Diag.log("probe", UrlUtil.mediaKind(f.url) + " " + r.state + " " + r.variants.joinToString("/") { it.tier.toString() })
            TvClient.ui(done)
        }
    }

    private class Page(val code: Int, val type: String, val size: Long, val body: ByteArray, val url: String)

    private fun get(url: String, headers: Map<String, String>, max: Int, range: String? = null): Page {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (range != null) { c.setRequestProperty("Range", range); c.setRequestProperty("Accept-Encoding", "identity") }
        try {
            val code = c.responseCode
            val size = c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull()
                ?: if (code == 200) c.getHeaderField("Content-Length")?.toLongOrNull() ?: -1 else -1
            val out = java.io.ByteArrayOutputStream()
            if (code < 400) c.inputStream.use { i ->
                val b = ByteArray(32 * 1024)
                while (out.size() < max) { val n = i.read(b, 0, minOf(b.size, max - out.size())); if (n < 0) break; out.write(b, 0, n) }
            }
            return Page(code, c.contentType.orEmpty().lowercase(), size, out.toByteArray(), c.url.toString())
        } finally { c.disconnect() }
    }

    /** Only a clear "not there" is called broken: some servers answer the phone's check differently than a player. */
    private fun refused(p: Page) = if (p.code == 404 || p.code == 410) Result(State.BROKEN) else Result(State.UNKNOWN)

    private fun look(ctx: Context, url: String, headers: Map<String, String>): Result = when (UrlUtil.mediaKind(url)) {
        "HLS" -> hls(ctx, url, headers)
        "DASH" -> get(url, headers, 3_000_000).let { p -> if (p.code >= 400) refused(p) else VideoInfo.dash(String(p.body)) }
        else -> file(url, headers)
    }

    private fun hls(ctx: Context, url: String, headers: Map<String, String>): Result {
        val p = get(url, headers, 3_000_000)
        if (p.code >= 400) return refused(p)
        val text = String(p.body)
        if ("#EXTM3U" !in text) return Result(if ("html" in p.type || text.isBlank()) State.BROKEN else State.UNKNOWN)
        val variants = VideoInfo.hlsVariants(text, p.url)
        if ("#EXT-X-STREAM-INF" !in text) {
            val h = try { firstPiece(ctx, text, p.url, headers) } catch (e: Exception) { null }
            return Result(State.OK, listOfNotNull(h), VideoInfo.hlsDuration(text), live = VideoInfo.hlsLive(text))
        }
        // the length is only in the playlist of one quality
        val one = variants.firstOrNull()?.let { try { String(get(it.url, headers, 5_000_000).body) } catch (e: Exception) { null } }.orEmpty()
        val live = VideoInfo.hlsLive(one)
        return Result(State.OK, variants, if ("#EXTINF" in one && !live) VideoInfo.hlsDuration(one) else -1, live = live, children = VideoInfo.hlsChildren(text, p.url))
    }

    /** A stream that does not say its quality: the first piece shows it. */
    private fun firstPiece(ctx: Context, text: String, base: String, headers: Map<String, String>): VideoInfo.Variant? {
        val parts = VideoInfo.hlsFirst(text, base).ifEmpty { return null }
        val f = File.createTempFile("probe", ".bin", ctx.cacheDir)
        try {
            f.outputStream().use { o -> for (u in parts) { val p = get(u, headers, 3_000_000); if (p.code >= 400) return null; o.write(p.body) } }
            val x = MediaExtractor()
            try {
                x.setDataSource(f.path)
                for (i in 0 until x.trackCount) {
                    val m = x.getTrackFormat(i)
                    if (m.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") && m.containsKey(MediaFormat.KEY_HEIGHT))
                        return m.getInteger(MediaFormat.KEY_HEIGHT).let { h -> VideoInfo.Variant(VideoInfo.tier(m.getInteger(MediaFormat.KEY_WIDTH), h), h, 0) }
                }
            } finally { x.release() }
            return null
        } finally { f.delete() }
    }

    private fun file(url: String, headers: Map<String, String>): Result {
        val p = get(url, headers, 64, "bytes=0-63")
        if (p.code >= 400) return refused(p)
        if ("text/html" in p.type) return Result(State.BROKEN)
        // Android reads the start (or end) of the file itself; a slow server must not hold the list back
        val job = media.submit<Pair<VideoInfo.Variant?, Long>> {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(url, headers)
                fun n(k: Int) = r.extractMetadata(k)?.toLongOrNull() ?: 0
                val w = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(); val h = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                (if (h > 0) VideoInfo.Variant(VideoInfo.tier(w, h), h, 0) else null) to (n(MediaMetadataRetriever.METADATA_KEY_DURATION).takeIf { it > 0 } ?: -1)
            } finally { r.release() }
        }
        val (v, ms) = try { job.get(15, TimeUnit.SECONDS) } catch (e: Exception) { null to -1L }
        return Result(State.OK, listOfNotNull(v), ms, p.size)
    }
}
