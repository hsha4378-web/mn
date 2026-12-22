package com.mn.kurdcast.common

/** YouTube links → YouTube's own TV page (youtube.com/tv), the one smart TVs show. No Android classes: unit tested. */
object YouTube {
    const val TV = "https://www.youtube.com/tv"

    private val idRx = Regex("[A-Za-z0-9_-]{11}")

    fun isYouTube(url: String): Boolean {
        val h = UrlUtil.host(url).lowercase()
        return h == "youtu.be" || h == "youtube.com" || h.endsWith(".youtube.com") || h == "youtube-nocookie.com" || h.endsWith(".youtube-nocookie.com")
    }

    private fun param(url: String, name: String): String? =
        url.substringBefore('#').substringAfter('?', "").split('&').firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.takeIf { it.isNotBlank() }

    fun videoId(url: String): String? {
        if (!isYouTube(url)) return null
        param(url, "v")?.let { v -> if (idRx.matches(v)) return v }
        val parts = url.substringAfter("://").substringBefore('?').substringBefore('#').split('/').drop(1).filter { it.isNotEmpty() }
        val id = if (UrlUtil.host(url).lowercase() == "youtu.be") parts.firstOrNull()
            else if (parts.size >= 2 && parts[0] in setOf("shorts", "live", "embed", "v", "e")) parts[1] else null
        return id?.takeIf { idRx.matches(it) }
    }

    /** "90", "90s", "1m30s", "1h2m3s" → seconds. */
    fun seconds(t: String?): Int {
        if (t.isNullOrBlank()) return 0
        t.toIntOrNull()?.let { return it.coerceAtLeast(0) }
        val m = Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(t) ?: return 0
        fun g(i: Int) = m.groupValues[i].toIntOrNull() ?: 0
        return g(1) * 3600 + g(2) * 60 + g(3)
    }

    /** The TV page for a YouTube link; a link that is not one video or playlist opens the TV home page. Null: not YouTube. */
    fun tvUrl(url: String): String? {
        if (!isYouTube(url)) return null
        val path = url.substringAfter("://").substringAfter('/', "")
        if (Regex("tv(?:[?#/].*)?").matches(path)) return url
        val id = videoId(url)
        val list = param(url, "list")?.takeIf { l -> l.all { it.isLetterOrDigit() || it == '_' || it == '-' } }
        if (id == null && list == null) return TV
        val q = ArrayList<String>()
        if (id != null) q.add("v=$id")
        if (list != null) q.add("list=$list")
        val t = seconds(param(url, "t") ?: param(url, "start"))
        if (t > 0) q.add("t=$t")
        val s = q.joinToString("&")
        return "$TV?$s#/watch?$s"
    }

    /** False when YouTube refused the TV page and sent us to the normal site. */
    fun isTvPage(url: String): Boolean = Regex("tv(?:[?#/].*)?").matches(url.substringAfter("://").substringAfter('/', ""))
}
