package com.mn.p2paim.device

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.mn.p2paim.core.Building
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

/** Two places joined by a pair of devices. [b] is null until the second place has been visited or picked. */
data class SavedLink(
    val id: String = UUID.randomUUID().toString(),
    val a: String,
    val b: String? = null,
    val name: String? = null,
    val note: String = "",
)

/** Everything the user saved. It stays on the phone until deleted; no internet or account is involved. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("sites", Context.MODE_PRIVATE)
    val sites = mutableStateListOf<Site>().apply { addAll(list("list", ::readSite)) }
    val links = mutableStateListOf<SavedLink>().apply { addAll(list("links", ::readLink)) }

    /** Buildings whose height the user entered. */
    val buildings = mutableStateListOf<Building>().apply { addAll(list("buildings", ::readBuilding)) }

    fun site(id: String) = sites.firstOrNull { it.id == id }

    fun save(site: Site) {
        val i = sites.indexOfFirst { it.id == site.id }
        if (i >= 0) sites[i] = site else sites.add(0, site)
        write()
    }

    /** A link without one of its ends means nothing, so it goes too. */
    fun delete(id: String) {
        sites.removeAll { it.id == id }
        links.removeAll { it.a == id || it.b == id }
        write()
    }

    fun saveLink(link: SavedLink) {
        val i = links.indexOfFirst { it.id == link.id }
        if (i >= 0) links[i] = link else links.add(0, link)
        write()
    }

    fun deleteLink(id: String) {
        links.removeAll { it.id == id }
        write()
    }

    fun linkOf(x: Site, y: Site) = links.firstOrNull { setOf(it.a, it.b) == setOf(x.id, y.id) }

    /** Replaces [old] by a building of [height] metres at [at]; a height of zero removes it. */
    fun setBuilding(old: Building?, at: LatLon, height: Double) {
        if (old != null) buildings.remove(old)
        if (height > 0) buildings.add(Building(null, old?.outline ?: listOf(at), height, true))
        write()
    }

    fun export(): String = JSONObject().put("app", "p2p-aim").put("sites", sitesJson()).put("links", linksJson())
        .put("buildings", buildingsJson()).toString(1)

    /** Adds what a file from [export] holds and returns the number of places; what is already here stays. */
    fun import(text: String): Int {
        val o = JSONObject(text)
        require(o.getString("app") == "p2p-aim")
        // All is read before anything changes, so that a damaged file changes nothing.
        val s = read(o.getJSONArray("sites"), ::readSite)
        val l = read(o.getJSONArray("links"), ::readLink)
        val b = read(o.getJSONArray("buildings"), ::readBuilding)
        sites += s.filter { n -> sites.none { it.id == n.id } }
        links += l.filter { n -> links.none { it.id == n.id } }
        buildings += b.filter { it !in buildings }
        write()
        return s.size
    }

    private fun write() = prefs.edit().putString("list", sitesJson().toString()).putString("links", linksJson().toString())
        .putString("buildings", buildingsJson().toString()).apply()

    private fun sitesJson() = JSONArray().also { a ->
        for (s in sites) a.put(JSONObject().apply {
            put("id", s.id); put("name", s.name)
            put("lat", s.pos.lat); put("lon", s.pos.lon); put("height", s.height)
            s.accuracy?.let { put("accuracy", it) }
            s.gpsAltitude?.let { put("alt", it) }
        })
    }

    private fun linksJson() = JSONArray().also { a ->
        for (l in links) a.put(JSONObject().put("id", l.id).put("a", l.a).putOpt("b", l.b).putOpt("name", l.name).put("note", l.note))
    }

    private fun buildingsJson() = JSONArray().also { a ->
        for (b in buildings) a.put(JSONObject().put("lat", b.outline[0].lat).put("lon", b.outline[0].lon).put("height", b.height))
    }

    private fun <T> list(key: String, one: (JSONObject) -> T) = read(JSONArray(prefs.getString(key, "[]")), one)
    private fun <T> read(a: JSONArray, one: (JSONObject) -> T) = List(a.length()) { one(a.getJSONObject(it)) }

    private fun readSite(o: JSONObject) = Site(
        o.getString("id"), o.getString("name"), LatLon(o.getDouble("lat"), o.getDouble("lon")), o.getDouble("height"),
        if (o.has("accuracy")) o.getDouble("accuracy") else null,
        if (o.has("alt")) o.getDouble("alt") else null,
    )

    private fun readLink(o: JSONObject) = SavedLink(
        o.getString("id"), o.getString("a"), if (o.has("b")) o.getString("b") else null,
        if (o.has("name")) o.getString("name") else null, o.optString("note"),
    )

    private fun readBuilding(o: JSONObject) =
        Building(null, listOf(LatLon(o.getDouble("lat"), o.getDouble("lon"))), o.getDouble("height"), true)
}
