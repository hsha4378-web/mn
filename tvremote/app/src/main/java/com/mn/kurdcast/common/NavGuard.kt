package com.mn.kurdcast.common

/**
 * Keeps a browser on the film site. Kurdish film sites (and the players they embed) hijack taps:
 * the play button opens an ad in a new window or sends the whole page to an ad. These rules let
 * the site's own pages through and stop the rest.
 */
object NavGuard {
    private val twoPartTlds = setOf("co", "com", "net", "org", "gov", "edu", "ac")

    /** "a.b.kurdcinama.com" → "kurdcinama.com", "x.site.com.iq" → "site.com.iq". */
    fun baseDomain(url: String): String {
        val h = UrlUtil.host(url).lowercase().removePrefix("www.")
        val p = h.split('.').filter { it.isNotEmpty() }
        if (p.size <= 2) return h
        val n = if (p[p.size - 2] in twoPartTlds && p.last().length == 2) 3 else 2
        return p.takeLast(n).joinToString(".")
    }

    fun sameSite(a: String, b: String): Boolean {
        val x = baseDomain(a); val y = baseDomain(b)
        return x.isNotEmpty() && x == y
    }

    /**
     * Can the page at [from] send the whole window to [to]?
     * [trusted] is true right after the user typed or picked an address (its redirects are fine).
     */
    fun allowTop(from: String, to: String, trusted: Boolean, sites: List<Site>): Boolean {
        if (AdBlock.isAd(to)) return false
        if (trusted) return true
        if (!from.startsWith("http")) return true
        if (sameSite(from, to)) return true
        if (Site.isSearchPage(from)) return true          // a search result was picked
        if (sites.any { it.matches(to) }) return true    // another Kurdish film site
        return false
    }

    /** A new window (window.open, target=_blank): only the site's own pages, in the same window. */
    fun allowPopup(from: String, to: String, sites: List<Site>): Boolean {
        if (!to.startsWith("http") || AdBlock.isAd(to)) return false
        return sameSite(from, to) || sites.any { it.matches(to) } || Site.isSearchPage(from)
    }

    /** Home page of a site ("/", "/index.php", "/?lang=ku"): never play a video by itself there. */
    fun isHomePage(url: String): Boolean {
        val path = url.substringAfter("://", "").substringAfter('/', "").substringBefore('?').substringBefore('#').trim('/')
        return path.isEmpty() || path.matches(Regex("(?i)(index|home|default)(\\.\\w+)?|ku|ckb|ar|en"))
    }

    /**
     * Where Back should go in a history of [urls] standing at [cur]: skips ads, redirect loops and,
     * when an ad site got in, every page of it, back to the film site [homeBase]. Negative steps, or null.
     */
    fun backSteps(urls: List<String>, cur: Int, homeBase: String): Int? {
        if (cur <= 0 || cur >= urls.size) return null
        val curUrl = urls[cur]
        val leaveForeign = homeBase.isNotEmpty() && baseDomain(curUrl) != homeBase && !Site.isSearchPage(curUrl)
        for (i in cur - 1 downTo 0) {
            val u = urls[i]
            if (!u.startsWith("http") || u == curUrl || AdBlock.isAd(u)) continue
            if (leaveForeign && baseDomain(u) != homeBase) continue
            return i - cur
        }
        return null
    }

    /** The site a page belongs to, when the user went there on purpose (typed, picked, a known site). */
    fun isHomeCandidate(url: String, trusted: Boolean, currentHome: String, sites: List<Site>): Boolean =
        url.startsWith("http") && !Site.isSearchPage(url) && !AdBlock.isAd(url) &&
            (currentHome.isEmpty() || trusted || sites.any { it.matches(url) })
}
