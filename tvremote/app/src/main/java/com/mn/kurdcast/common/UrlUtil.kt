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

    private val episodeWords = Regex("""(?i)(?<![a-z])(episode|episod|ep|part|alqa|elqe|xelek|hal[qg]a|al-?halqa|الحلقة|حلقة|ئەڵقەی|ئەڵقە|ئەلقە|ئەڵقه|ئه‌ڵقه‌|بەشی|بەش|s\d+e)[-_ =./]?(\d{1,3})(?!\d)""")

    /**
     * Next (delta = 1) or previous (delta = -1) episode of a link, by the episode number in it:
     * ".../episode-5/" → ".../episode-6/", "...?ep=09" → "...?ep=10", "...-alqa-3" → "...-alqa-4".
     * Falls back to the last number in the path when it is short (1–3 digits). Null when nothing fits.
     */
    fun nextEpisode(url: String, delta: Int = 1): String? {
        val decoded = try { java.net.URLDecoder.decode(url, "UTF-8") } catch (e: Exception) { url }
        val src = if (decoded != url && episodeWords.containsMatchIn(decoded) && !episodeWords.containsMatchIn(url)) decoded else url
        val m = episodeWords.findAll(src).lastOrNull()
        val group = if (m != null) m.groups[2]!! else {
            // last short number in the path (not in the host, not a year)
            val pathStart = src.indexOf('/', src.indexOf("://").let { if (it < 0) 0 else it + 3 })
            if (pathStart < 0) return null
            Regex("""(?<![0-9])(\d{1,3})(?![0-9])""").findAll(src, pathStart).lastOrNull()?.groups?.get(1) ?: return null
        }
        val n = group.value.toInt() + delta
        if (n < 1) return null
        val text = n.toString().padStart(group.value.length, '0')
        return src.substring(0, group.range.first) + text + src.substring(group.range.last + 1)
    }

    fun episodeNumber(url: String): Int? = episodeWords.findAll(url).lastOrNull()?.groups?.get(2)?.value?.toIntOrNull()

    /** Requests that look like an advert video rather than the film. */
    fun looksLikeAd(url: String): Boolean {
        val u = url.lowercase(Locale.ROOT)
        return listOf("/ads/", "/ad/", "vast", "preroll", "pre-roll", "advert", "doubleclick", "/promo", "adserver", "imasdk", "banner").any { u.contains(it) }
    }

    /** Higher is better when choosing which found video is the film. */
    fun mediaScore(url: String): Int {
        val u = url.lowercase(Locale.ROOT)
        var s = 0
        if (looksLikeAd(u)) s -= 100
        if (u.contains(".m3u8")) s += 30
        if (u.contains("master") || u.contains("playlist") || u.contains("index.m3u8")) s += 10
        if (u.contains("chunklist") || u.contains("/hls/") && u.contains("_")) s -= 2
        if (u.endsWith(".mp4") || u.contains(".mp4?")) s += 20
        if (u.contains("1080")) s += 4 else if (u.contains("720")) s += 3
        if (u.contains("trailer") || u.contains("preview") || u.contains("sample")) s -= 30
        return s
    }
}
