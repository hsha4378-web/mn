package com.mn.kurdcast.common

import java.util.Locale

/** What the videos found on a page really are: quality, length, size. Pure: unit tested; the network part is VideoProbe. */
object VideoInfo {
    /** One quality inside a stream. [tier] is the usual name (1080), [height] the real number of lines (800 for a wide film). */
    class Variant(val tier: Int, val height: Int, val bps: Long, val url: String = "")

    enum class State { CHECKING, OK, UNKNOWN, BROKEN }

    /** What a check found. [variants]: best first; [children]: addresses that belong to this stream. */
    class Result(val state: State, val variants: List<Variant> = emptyList(), val durationMs: Long = -1, val size: Long = -1,
                 val live: Boolean = false, val children: Set<String> = emptySet())

    class Found(val url: String, val referer: String = "", val label: String = "")

    /**
     * One line of the list. [maxHeight]: the quality the TV must play from a stream with several, or 0.
     * [source] numbers different links of the same quality, or 0. [auto]: the player follows the internet speed.
     */
    class Row(val found: Found, val state: State, val tier: Int, val maxHeight: Int, val size: Long, val sizeAbout: Boolean,
              val durationMs: Long, val live: Boolean, val short: Boolean, val auto: Boolean, var source: Int = 0, var best: Boolean = false)

    fun tier(w: Int, h: Int): Int {
        val long = maxOf(w, h); val lines = minOf(w, h).let { if (w <= 0 || h <= 0) h else maxOf(it, long * 9 / 16) }
        return when {
            lines <= 0 -> 0
            lines >= 1900 -> 2160
            lines >= 1300 -> 1440
            lines >= 1000 -> 1080
            lines >= 660 -> 720
            lines >= 440 -> 480
            lines >= 320 -> 360
            else -> 240
        }
    }

    private val hint = Regex("""(?<![0-9a-z])(?:(2160|1440|1080|720|480|360|240)(?:p\d{0,2})?|(4k|uhd)|(fhd|fullhd)|(hd))(?![0-9a-z])""")

    /** A quality written in a name or address ("film-1080p.mp4", "HD"), or 0. */
    fun tierIn(text: String): Int {
        val m = hint.findAll(text.lowercase(Locale.ROOT)).toList()
        val x = m.firstOrNull { it.groupValues[1].isNotEmpty() } ?: m.firstOrNull() ?: return 0
        return x.groupValues[1].toIntOrNull() ?: if (x.groupValues[2].isNotEmpty()) 2160 else if (x.groupValues[3].isNotEmpty()) 1080 else 720
    }

    // ---------- HLS ----------
    private fun attr(line: String, name: String): String =
        Regex("""(?:^|[,:])$name=("[^"]*"|[^,]*)""").find(line)?.groupValues?.get(1)?.trim('"').orEmpty()

    fun resolve(base: String, ref: String): String = try { java.net.URL(java.net.URL(base), ref).toString() } catch (e: Exception) { ref }

    /** Qualities of a master playlist, best first, one for each; empty for a plain one. */
    fun hlsVariants(text: String, base: String): List<Variant> {
        val l = text.lines().map { it.trim() }
        val out = ArrayList<Variant>()
        for (i in l.indices) if (l[i].startsWith("#EXT-X-STREAM-INF")) {
            val uri = l.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: continue
            val res = attr(l[i], "RESOLUTION").lowercase().split('x').map { it.toIntOrNull() ?: 0 }
            val w = res.getOrElse(0) { 0 }; val h = res.getOrElse(1) { 0 }
            val bps = (attr(l[i], "AVERAGE-BANDWIDTH").toLongOrNull() ?: attr(l[i], "BANDWIDTH").toLongOrNull()) ?: 0
            val t = tier(w, h).takeIf { it > 0 } ?: tierIn(attr(l[i], "NAME")).takeIf { it > 0 } ?: tierIn(uri)
            // sound only
            if (h == 0 && attr(l[i], "CODECS").let { c -> c.isNotEmpty() && c.split(',').all { it.trim().startsWith("mp4a") || it.trim().startsWith("ac-3") } }) continue
            out.add(Variant(t, minOf(w, h).takeIf { h > w && w > 0 } ?: h, bps, resolve(base, uri)))
        }
        return best(out)
    }

    private fun best(l: List<Variant>) = l.sortedWith(compareByDescending<Variant> { it.tier }.thenByDescending { it.height }.thenByDescending { it.bps }).distinctBy { it.tier }

    /** Every playlist address inside a master, to hide them as separate videos. */
    fun hlsChildren(text: String, base: String): Set<String> = text.lines().map { it.trim() }.mapNotNull { x ->
        if (x.startsWith("#EXT-X-MEDIA") || x.startsWith("#EXT-X-I-FRAME")) attr(x, "URI").ifEmpty { null } else if (x.isEmpty() || x.startsWith("#")) null else x
    }.map { resolve(base, it) }.toSet()

    fun hlsDuration(text: String): Long = Regex("""#EXTINF:\s*([\d.]+)""").findAll(text).sumOf { ((it.groupValues[1].toDoubleOrNull() ?: 0.0) * 1000).toLong() }
    fun hlsLive(text: String) = "#EXTINF" in text && "#EXT-X-ENDLIST" !in text && "PLAYLIST-TYPE:VOD" !in text

    /** The start of a plain playlist (its init part and first piece), to look at the picture; empty when it is locked. */
    fun hlsFirst(text: String, base: String): List<String> {
        if (Regex("#EXT-X-KEY:.*METHOD=(?!NONE)").containsMatchIn(text) || "#EXT-X-BYTERANGE" in text) return emptyList()
        val l = text.lines().map { it.trim() }
        val first = l.firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return emptyList()
        val map = l.firstOrNull { it.startsWith("#EXT-X-MAP") }?.let { attr(it, "URI") }?.takeIf { it.isNotEmpty() }
        return listOfNotNull(map, first).map { resolve(base, it) }
    }

    // ---------- DASH ----------
    fun dash(text: String): Result {
        val out = Regex("<Representation\\b[^>]*>").findAll(text).mapNotNull { m ->
            fun a(n: String) = Regex("\\b$n=\"(\\d+)\"").find(m.value)?.groupValues?.get(1)?.toLongOrNull() ?: 0
            val h = a("height").toInt(); if (h == 0) null else Variant(tier(a("width").toInt(), h), h, a("bandwidth"))
        }.toList()
        val d = Regex("mediaPresentationDuration=\"PT(?:([\\d.]+)H)?(?:([\\d.]+)M)?(?:([\\d.]+)S)?\"").find(text)?.groupValues
        val ms = if (d == null) -1 else (((d[1].toDoubleOrNull() ?: 0.0) * 3600 + (d[2].toDoubleOrNull() ?: 0.0) * 60 + (d[3].toDoubleOrNull() ?: 0.0)) * 1000).toLong()
        return Result(State.OK, best(out), ms, live = "type=\"dynamic\"" in text)
    }

    // ---------- the list ----------
    private const val SHORT = 4 * 60_000L

    /** The lines to show, best first. Pieces of a stream, dead links and copies are left out; adverts and trailers go last. */
    fun rows(found: List<Found>, check: (Found) -> Result?): List<Row> {
        val all = found.map { it to (check(it) ?: Result(State.CHECKING)) }
        val inside = all.flatMap { it.second.children }.toSet()
        var list = all.filter { it.first.url !in inside }
        if (list.any { it.second.state == State.OK }) list = list.filter { it.second.state != State.BROKEN }
        val longest = list.maxOfOrNull { it.second.durationMs } ?: -1
        val rows = ArrayList<Row>()
        for ((f, r) in list) {
            val short = UrlUtil.looksLikeAd(f.url) || !r.live && r.durationMs in 0 until SHORT && longest > 3 * r.durationMs
            fun size(v: Variant?) = if (r.size > 0) r.size else if (v != null && v.bps > 0 && r.durationMs > 0) v.bps / 8 * (r.durationMs / 1000) else -1
            val named = r.variants.filter { it.tier > 0 }
            if (named.size > 1) {
                for (v in named) rows.add(Row(f, r.state, v.tier, v.height, size(v), r.size <= 0, r.durationMs, r.live, short, false))
                rows.add(Row(f, r.state, 0, 0, -1, true, r.durationMs, r.live, short, true))
            } else {
                val v = r.variants.firstOrNull()
                val t = v?.tier?.takeIf { it > 0 } ?: tierIn(f.label).takeIf { it > 0 } ?: tierIn(f.url.substringAfter("://").substringAfter('/'))
                rows.add(Row(f, r.state, t, 0, size(v), r.size <= 0, r.durationMs, r.live, short, false))
            }
        }
        // the same file again with a new key in its address: the last one is the fresh one
        val seen = HashSet<String>()
        val out = rows.asReversed().filter { seen.add(it.found.url.substringBefore('?') + "|" + it.tier + it.auto + "|" + if ('?' in it.found.url && it.state != State.OK) it.found.url else "${it.size}|${it.durationMs / 5000}") }.asReversed()
            .sortedWith(compareBy<Row>({ it.short }, { it.state == State.BROKEN }, { it.auto }).thenByDescending { it.tier }.thenByDescending { it.size })
        for ((_, same) in out.filter { !it.short && it.state != State.BROKEN }.groupBy { it.tier to it.auto }) if (same.size > 1) same.forEachIndexed { i, r -> r.source = i + 1 }
        // 4K is too much for many TV boxes, so the suggestion stops at 1080
        val good = out.filter { !it.short && it.state == State.OK && it.tier > 0 }
        (good.firstOrNull { it.tier <= 1080 } ?: good.lastOrNull())?.best = true
        return out
    }

    /** "سەیری فیلمی Inception بکە | Kurd Cinema" → without the site's own name at the end. */
    fun cleanTitle(title: String, host: String): String {
        val t = title.replace(Regex("\\s+"), " ").trim()
        val parts = t.split(Regex(" [|–—•·»-] "))
        if (parts.size < 2) return t
        val site = host.removePrefix("www.").substringBefore('.').lowercase(Locale.ROOT)
        fun isSite(p: String) = p.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.let { it.isNotEmpty() && (it == site || site.length > 3 && it.contains(site)) }
        val kept = parts.filterNot { isSite(it) }
        return (if (kept.isEmpty()) parts else kept).joinToString(" - ")
    }

    /** A file name worth showing ("Inception 2010 KurdSub"), or "" for codes such as "a8f3e91c" and "index". */
    fun fileTitle(url: String): String {
        val n = UrlUtil.titleOf(url)
        if (n == UrlUtil.host(url)) return ""
        val words = n.split(' ', '.', '+').filter { it.isNotEmpty() }
        val real = words.filter { w -> w.length >= 3 && w.all { it.isLetter() } && w.lowercase() !in setOf("index", "master", "video", "playlist", "chunklist", "manifest", "stream", "hls", "file", "movie", "source") }
        return if (real.isNotEmpty() && real.sumOf { it.length } * 2 >= n.count { it.isLetterOrDigit() } - words.sumOf { w -> if (w.all { it.isDigit() } && w.length <= 4) w.length else 0 }) n else ""
    }

    fun sizeText(b: Long): String = if (b >= 1_000_000_000) String.format(Locale.ROOT, "%.1f GB", b / 1e9) else "${(b / 1_000_000).coerceAtLeast(1)} MB"
}
