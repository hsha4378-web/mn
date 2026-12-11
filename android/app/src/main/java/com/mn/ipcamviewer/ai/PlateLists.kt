package com.mn.ipcamviewer.ai

import android.content.Context
import org.json.JSONArray

/**
 * Black list: an alert when the plate is seen. White list: known vehicles (family, staff), not saved
 * in the detections log and no alert. Stored in the app's private settings.
 */
class PlateLists private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ipcam", Context.MODE_PRIVATE)

    @Synchronized fun get(list: PlateList): List<String> =
        runCatching { JSONArray(prefs.getString(prefKey(list), "[]")) }.getOrDefault(JSONArray()).let { arr ->
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }

    @Synchronized fun set(list: PlateList, plates: List<String>) {
        val clean = plates.map { Plates.normalize(it) }.filter { it.isNotEmpty() }.distinctBy { PlateMatch.key(it) }
        prefs.edit().putString(prefKey(list), JSONArray(clean).toString()).apply()
    }

    /** adds the plate to [list] and takes it off the other list */
    @Synchronized fun add(list: PlateList, plate: String) {
        val k = PlateMatch.key(plate)
        if (k.isEmpty()) return
        val other = if (list == PlateList.BLACK) PlateList.WHITE else PlateList.BLACK
        set(other, get(other).filter { PlateMatch.key(it) != k })
        set(list, get(list).filter { PlateMatch.key(it) != k } + plate)
    }

    @Synchronized fun remove(list: PlateList, plate: String) {
        val k = PlateMatch.key(plate)
        set(list, get(list).filter { PlateMatch.key(it) != k })
    }

    fun find(plate: String): PlateList? = PlateMatch.find(plate, get(PlateList.BLACK), get(PlateList.WHITE))

    private fun prefKey(list: PlateList) = if (list == PlateList.BLACK) "plate_black" else "plate_white"

    companion object {
        @Volatile private var instance: PlateLists? = null
        fun get(context: Context): PlateLists =
            instance ?: synchronized(this) { instance ?: PlateLists(context).also { instance = it } }
    }
}
