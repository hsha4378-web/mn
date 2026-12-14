package com.mn.ipcamviewer.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup file of all cameras (with their user names and passwords), the plate lists and the screen
 * settings, as JSON (pure Kotlin, unit tested). The PIN is never in it.
 */
object Backup {
    const val FORMAT = "ipcamviewer-backup"
    const val VERSION = 1

    /** settings copied to and from the file (all in the "ipcam" preferences) */
    val SETTING_KEYS = listOf(
        "grid", "overlay", "startup", Logins.KEY,
        "alert_people", "alert_vehicles", "alert_offline", "alert_from", "alert_to",
    )

    class Parsed(
        val cameras: List<Camera>,
        val black: List<String>,
        val white: List<String>,
        val settings: Map<String, Any>,
    )

    fun build(cameras: List<Camera>, black: List<String>, white: List<String>, settings: Map<String, Any?>, now: Long): String =
        JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("created", now)
            put("cameras", JSONArray().apply { cameras.forEach { put(it.toJson()) } })
            put("plateBlack", JSONArray(black))
            put("plateWhite", JSONArray(white))
            put("settings", JSONObject().apply {
                for ((k, v) in settings) if (k in SETTING_KEYS && v != null) put(k, v)
            })
        }.toString(2)

    /** also takes a plain list of cameras; throws IllegalArgumentException when the file is not a backup */
    fun parse(text: String): Parsed {
        val t = text.trim().removePrefix("\uFEFF")
        if (t.startsWith("[")) return Parsed(cameras(JSONArray(t)), emptyList(), emptyList(), emptyMap())
        val o = runCatching { JSONObject(t) }.getOrNull() ?: throw IllegalArgumentException("not JSON")
        if (o.optString("format") != FORMAT) throw IllegalArgumentException("not a backup of this app")
        val s = o.optJSONObject("settings")
        val settings = LinkedHashMap<String, Any>()
        if (s != null) for (k in SETTING_KEYS) if (s.has(k)) settings[k] = s.get(k)
        return Parsed(cameras(o.optJSONArray("cameras") ?: JSONArray()), strings(o.optJSONArray("plateBlack")), strings(o.optJSONArray("plateWhite")), settings)
    }

    /** cameras of [backup] added to [current]: a camera with the same id is replaced, others are kept */
    fun merge(current: List<Camera>, backup: List<Camera>): List<Camera> {
        val out = current.toMutableList()
        for (c in backup) {
            val i = out.indexOfFirst { it.id == c.id }
            if (i >= 0) out[i] = c else out.add(c)
        }
        return out
    }

    private fun cameras(arr: JSONArray) = (0 until arr.length()).mapNotNull { i ->
        arr.optJSONObject(i)?.let { runCatching { Camera.fromJson(it) }.getOrNull() }
    }.filter { it.url.isNotBlank() || it.host.isNotBlank() }

    private fun strings(arr: JSONArray?) =
        if (arr == null) emptyList() else (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
}
