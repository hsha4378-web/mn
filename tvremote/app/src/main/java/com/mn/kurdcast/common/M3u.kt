package com.mn.kurdcast.common

/** IPTV playlist (M3U / M3U8 with #EXTINF lines). */
object M3u {
    data class Channel(val name: String, val url: String, val logo: String = "", val group: String = "")

    private val attr = Regex("""([a-zA-Z-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name = ""; var logo = ""; var group = ""
        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", true) -> {
                    val attrs = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    logo = attrs["tvg-logo"].orEmpty()
                    group = attrs["group-title"].orEmpty()
                    val i = firstCommaOutsideQuotes(line)
                    name = (if (i >= 0) line.substring(i + 1).trim() else "").ifBlank { attrs["tvg-name"].orEmpty() }
                }
                line.startsWith("#EXTGRP:", true) -> group = line.substringAfter(':').trim()
                line.startsWith("#") -> {}
                line.contains("://") -> {
                    out.add(Channel(name.ifBlank { UrlUtil.titleOf(line) }, line, logo, group))
                    name = ""; logo = ""; group = ""
                }
            }
        }
        return out
    }

    /** The title starts after the first comma that is not inside a quoted attribute. */
    private fun firstCommaOutsideQuotes(s: String): Int {
        var inQ = false
        for (i in s.indices) { val c = s[i]; if (c == '"') inQ = !inQ else if (c == ',' && !inQ) return i }
        return -1
    }
}
