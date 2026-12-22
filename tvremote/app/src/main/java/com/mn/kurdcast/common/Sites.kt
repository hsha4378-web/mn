package com.mn.kurdcast.common

import org.json.JSONArray
import org.json.JSONObject

/** Kurdish film sites with their settings. Sites without an address are found by a search the first time. */
data class Site(
    val id: String,
    val name: String,
    val url: String,
    val autoPlay: Boolean = true,   // play the film's video in the native player as soon as it is found
    val desktop: Boolean = false,   // pretend to be a computer
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("url", url).put("auto", autoPlay).put("desktop", desktop)

    fun matches(pageUrl: String): Boolean {
        if (url.isBlank()) return false
        val a = UrlUtil.host(url).removePrefix("www.").lowercase()
        val b = UrlUtil.host(pageUrl).removePrefix("www.").lowercase()
        return a.isNotEmpty() && (a == b || b.endsWith(".$a"))
    }

    companion object {
        fun fromJson(o: JSONObject) = Site(o.optString("id"), o.optString("name"), o.optString("url"), o.optBoolean("auto", true), o.optBoolean("desktop", false))

        val DEFAULTS = listOf(
            Site("kurdcinema", "کورد سینەما · Kurd Cinema", "https://kurdcinama.com"),
            Site("kurdsubtitle", "کورد سەبتایتڵ · Kurd Subtitle", "https://kurdsubtitle.net"),
            Site("shafilm", "شا فیلم · Sha Film", ""),
            Site("kurdmovie", "کورد مووڤی · Kurd Movie", ""),
            Site("kdrama", "کەی دراما · K-Drama", ""),
            Site("kurddrama", "کورد دراما · Kurd Drama", ""),
            Site("kurdbin", "کورد بین · Kurd Bin", ""),
        )

        /** Not film sites, but full of video. YouTube opens as YouTube's own TV page. */
        val VIDEO = listOf(
            Site("youtube", "یوتیوب · YouTube", "https://www.youtube.com"),
            Site("facebook", "فەیسبووک · Facebook", "https://www.facebook.com/watch"),
            Site("tiktok", "تیکتۆک · TikTok", "https://www.tiktok.com"),
            Site("dailymotion", "دەیلیمۆشن · Dailymotion", "https://www.dailymotion.com"),
        )

        fun withVideoSites(list: List<Site>): List<Site> {
            val new = VIDEO.filter { v -> list.none { it.id == v.id || it.matches(v.url) } }
            return new.filter { it.id == "youtube" } + list + new.filter { it.id != "youtube" }
        }

        fun listFrom(json: String?): List<Site> = try {
            val a = JSONArray(json ?: return DEFAULTS)
            List(a.length()) { fromJson(a.getJSONObject(it)) }
        } catch (e: Exception) { DEFAULTS }

        fun toJson(list: List<Site>): String = JSONArray(list.map { it.toJson() }).toString()

        /** Search used for a site that has no address yet. */
        fun searchUrl(s: Site): String =
            "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s.name.substringAfter("· ", s.name) + " کوردی فیلم", "UTF-8")

        fun isSearchPage(url: String): Boolean {
            val h = UrlUtil.host(url).lowercase()
            return h.contains("google.") || h.contains("bing.") || h.contains("duckduckgo.") || h.contains("yahoo.") ||
                h.contains("gstatic.") || h.contains("googleusercontent.") || h.contains("youtube.") || h.contains("facebook.") || h.contains("instagram.")
        }
    }
}
