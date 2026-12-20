package com.mn.kurdcast.common

import java.util.Locale

/** Pure helpers for links: no Android classes, so they are unit tested. */
object UrlUtil {
    private val urlRegex = Regex("""(?i)\b((?:https?|rtsp|rtmp)://[^\s<>"'«»]+)""")
    private val mediaExt = listOf(".m3u8", ".mpd", ".mp4", ".mkv", ".webm", ".mov", ".avi", ".flv", ".m4v", ".mp3", ".m4a", ".aac", ".ts")
    private val playlistExt = listOf(".m3u8", ".mpd")

    /** First link inside shared text ("Watch this: https://x.y/z ..."); a bare domain gets https://. */
    fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        urlRegex.find(text)?.let { return it.value.trimEnd('.', ',', ')', ']', '،', '؛') }
        val t = text.trim()
        if (!t.contains(' ') && t.contains('.') && !t.startsWith(".")) return "https://$t"
        return null
    }

    /** Fixes what people type: spaces, missing scheme, Arabic/Kurdish digits. */
    fun normalize(input: String): String {
        var s = toLatinDigits(input).trim().replace("\u200c", "").replace("\u200f", "").replace("\u200e", "")
        if (s.isEmpty()) return s
        if (!Regex("(?i)^[a-z][a-z0-9+.-]*://").containsMatchIn(s)) s = "https://$s"
        return s.replace(" ", "%20")
    }

    fun toLatinDigits(s: String): String = buildString(s.length) {
        for (c in s) append(
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> c
            }
        )
    }

    private fun path(url: String): String =
        url.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)

    /** A link the native player can play directly (file or stream), not a web page. */
    fun isDirectMedia(url: String): Boolean {
        val u = url.lowercase(Locale.ROOT)
        if (u.startsWith("rtsp://") || u.startsWith("rtmp://")) return true
        val p = path(url)
        if (mediaExt.any { p.endsWith(it) }) return true
        // links like .../master.m3u8?token=… or …/video.mp4/index
        return playlistExt.any { p.contains(it) } || p.contains(".mp4/")
    }

    /** Requests a web page makes that are worth offering as "found videos" (no HLS segments). */
    fun isSniffableMedia(url: String): Boolean {
        val p = path(url)
        if (p.endsWith(".ts") || p.endsWith(".m4s") || p.endsWith(".aac") || p.endsWith(".mp3") || p.endsWith(".m4a")) return false
        if (p.endsWith(".key") || p.endsWith(".vtt") || p.endsWith(".srt") || p.endsWith(".js") || p.endsWith(".css")) return false
        return p.contains(".m3u8") || p.endsWith(".mpd") || p.endsWith(".mp4") || p.endsWith(".mkv") ||
            p.endsWith(".webm") || p.endsWith(".m4v") || p.endsWith(".mov") || p.contains(".mp4/")
    }

    fun mediaKind(url: String): String {
        val p = path(url)
        return when {
            p.contains(".m3u8") -> "HLS"
            p.endsWith(".mpd") -> "DASH"
            p.endsWith(".mkv") -> "MKV"
            p.endsWith(".webm") -> "WEBM"
            else -> "MP4"
        }
    }

    fun subtitleMime(url: String): String {
        val p = path(url)
        return when {
            p.endsWith(".vtt") -> "text/vtt"
            p.endsWith(".ass") || p.endsWith(".ssa") -> "text/x-ssa"
            p.endsWith(".ttml") || p.endsWith(".xml") || p.endsWith(".dfxp") -> "application/ttml+xml"
            else -> "application/x-subrip"
        }
    }

    fun host(url: String): String =
        url.substringAfter("://", url).substringBefore('/').substringBefore('?').substringAfter('@').substringBefore(':')

    /** A readable title for a link: the last path part without extension, or the host. */
    fun titleOf(url: String): String {
        val p = url.substringBefore('?').substringBefore('#').trimEnd('/')
        val last = p.substringAfterLast('/', "")
        val name = try { java.net.URLDecoder.decode(last, "UTF-8") } catch (e: Exception) { last }
        val base = name.substringBeforeLast('.')
        return if (base.isBlank() || p.substringAfter("://").indexOf('/') < 0 || base.equals("index", true) || base.equals("master", true) || base.equals("playlist", true))
            host(url) else base.replace('_', ' ').replace('-', ' ')
    }

    fun formatTime(ms: Long): String {
        if (ms < 0) return "--:--"
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%02d:%02d", m, sec)
    }

    /** "bytes=100-" / "bytes=100-200" / "bytes=-500" → inclusive range inside [0, size), or null. */
    fun parseRange(header: String?, size: Long): LongRange? {
        if (header == null || !header.startsWith("bytes=") || size <= 0) return null
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val a = spec.substringBefore('-').trim()
        val b = spec.substringAfter('-', "").trim()
        return try {
            when {
                a.isEmpty() && b.isNotEmpty() -> { val n = b.toLong(); if (n <= 0) null else maxOf(0, size - n)..(size - 1) }
                a.isNotEmpty() -> {
                    val start = a.toLong()
                    val end = if (b.isEmpty()) size - 1 else minOf(b.toLong(), size - 1)
                    if (start > end || start >= size) null else start..end
                }
                else -> null
            }
        } catch (e: NumberFormatException) { null }
    }
}
