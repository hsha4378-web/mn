package com.mn.p2paim.device

import com.mn.p2paim.core.CoordParser
import com.mn.p2paim.core.LatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Short map links (maps.app.goo.gl) hold no coordinates: follow them until an address that does. */
object LinkResolver {
    suspend fun find(text: String): LatLon? {
        CoordParser.parse(text)?.let { return it }
        val first = CoordParser.firstLink(text) ?: return null
        return withContext(Dispatchers.IO) { runCatching { follow(first) }.getOrNull() }
    }

    private fun follow(start: String): LatLon? {
        var url = URL(start.replaceFirst("http://", "https://"))
        repeat(8) {
            if (!isMaps(url)) return null
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            try {
                val next = c.getHeaderField("Location")
                if (next == null) {
                    // The static preview picture in the page is centred on the pin.
                    val page = c.inputStream.bufferedReader().use { r ->
                        val buf = CharArray(400_000)
                        var n = 0
                        while (n < buf.size) { val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k }
                        String(buf, 0, n)
                    }
                    return Regex("""(?:center|markers)=-?[\d.]+(?:%2C|,)-?[\d.]+""").find(page)
                        ?.let { CoordParser.parse(it.value) }
                }
                url = URL(url, next)
                CoordParser.parse(java.net.URLDecoder.decode(url.toString(), "UTF-8"))?.let { return it }
            } finally {
                c.disconnect()
            }
        }
        return null
    }

    private fun isMaps(u: URL) = u.protocol == "https" &&
        (u.host == "goo.gl" || u.host.endsWith(".goo.gl") || Regex("""(.*\.)?google\.[a-z.]{2,6}""").matches(u.host))
}
