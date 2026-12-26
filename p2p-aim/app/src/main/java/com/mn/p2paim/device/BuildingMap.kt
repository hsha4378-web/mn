package com.mn.p2paim.device

import android.content.Context
import com.mn.p2paim.core.Building
import com.mn.p2paim.core.BuildingTags
import com.mn.p2paim.core.LatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Buildings and towers along a line from OpenStreetMap, kept for offline use. Many places are not mapped there. */
class BuildingMap(context: Context) {
    private val dir = File(context.filesDir, "buildings").apply { mkdirs() }

    /** Null when nothing is on the phone and there is no internet. */
    suspend fun along(a: LatLon, b: LatLon): List<Building>? = withContext(Dispatchers.IO) {
        val line = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", a.lat, a.lon, b.lat, b.lon)
        val file = File(dir, "$line.json")
        val fresh = System.currentTimeMillis() - file.lastModified() < 30L * 86_400_000
        val text = if (file.exists() && fresh) file.readText() else {
            HOSTS.firstNotNullOfOrNull { h -> runCatching { ask(h, line) }.getOrNull() }?.also { file.writeText(it) }
                ?: if (file.exists()) file.readText() else return@withContext null
        }
        runCatching { parse(text) }.getOrElse { file.delete(); null }
    }

    private fun ask(host: String, line: String): String {
        val query = "[out:json][timeout:25];(way[\"building\"](around:15,$line);" +
            "nw[\"man_made\"~\"^(tower|chimney|silo|mast|water_tower|communications_tower)$\"](around:15,$line););out tags geom 3000;"
        val c = URL("https://$host/api/interpreter").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 40_000
        c.setRequestProperty("User-Agent", "P2PAim/1.1 (Android)")
        c.doOutput = true
        try {
            c.outputStream.use { it.write("data=${URLEncoder.encode(query, "UTF-8")}".toByteArray()) }
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val text = c.inputStream.bufferedReader().use { it.readText() }
            // An overloaded server answers 200 with a "remark" and an incomplete list.
            if (JSONObject(text).has("remark")) throw IOException("incomplete")
            return text
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private val HOSTS = listOf("overpass.openstreetmap.fr", "overpass-api.de")

        fun parse(json: String): List<Building> {
            val a = JSONObject(json).getJSONArray("elements")
            return (0 until a.length()).mapNotNull { i ->
                val e = a.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: JSONObject()
                fun tag(k: String) = tags.optString(k).ifEmpty { null }
                val g = e.optJSONArray("geometry")
                val outline = when {
                    g != null -> (0 until g.length()).mapNotNull { g.optJSONObject(it) }.map { LatLon(it.getDouble("lat"), it.getDouble("lon")) }
                    e.has("lat") -> listOf(LatLon(e.getDouble("lat"), e.getDouble("lon")))
                    else -> emptyList()
                }
                if (outline.isEmpty()) null
                else Building(tag("name:ckb") ?: tag("name:ku") ?: tag("name"), outline, BuildingTags.height(::tag))
            }
        }
    }
}
