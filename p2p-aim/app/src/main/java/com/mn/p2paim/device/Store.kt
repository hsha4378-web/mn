package com.mn.p2paim.device

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.mn.p2paim.core.LatLon
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A place where a device stands. [height] is the antenna's height above the ground in metres. */
data class Site(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val pos: LatLon,
    val height: Double = 6.0,
    /** Metres; null when the place came from a link or the map. */
    val accuracy: Double? = null,
    val gpsAltitude: Double? = null,
)

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("sites", Context.MODE_PRIVATE)
    val sites = mutableStateListOf<Site>().apply { addAll(load()) }

    fun save(site: Site) {
        val i = sites.indexOfFirst { it.id == site.id }
        if (i >= 0) sites[i] = site else sites.add(0, site)
        write()
    }

    fun delete(id: String) {
        sites.removeAll { it.id == id }
        write()
    }

    private fun write() {
        val a = JSONArray()
        for (s in sites) a.put(JSONObject().apply {
            put("id", s.id); put("name", s.name)
            put("lat", s.pos.lat); put("lon", s.pos.lon); put("height", s.height)
            s.accuracy?.let { put("accuracy", it) }
            s.gpsAltitude?.let { put("alt", it) }
        })
        prefs.edit().putString("list", a.toString()).apply()
    }

    private fun load(): List<Site> {
        val a = JSONArray(prefs.getString("list", null) ?: return emptyList())
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Site(
                o.getString("id"), o.getString("name"), LatLon(o.getDouble("lat"), o.getDouble("lon")),
                o.getDouble("height"),
                if (o.has("accuracy")) o.getDouble("accuracy") else null,
                if (o.has("alt")) o.getDouble("alt") else null,
            )
        }
    }
}
