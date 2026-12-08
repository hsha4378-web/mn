package com.mn.ipcamviewer.data

import android.content.Context
import org.json.JSONArray

/** Cameras and settings, stored as JSON in private app storage. */
class CameraStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ipcam", Context.MODE_PRIVATE)
    val cameras: MutableList<Camera> = mutableListOf()

    var gridColumns: Int
        get() = prefs.getInt("grid", 0)
        set(v) = prefs.edit().putInt("grid", v).apply()

    var showOverlay: Boolean
        get() = prefs.getBoolean("overlay", true)
        set(v) = prefs.edit().putBoolean("overlay", v).apply()

    /** camera opened full screen when the app starts ("" = show the grid) */
    var startupCameraId: String
        get() = prefs.getString("startup", "") ?: ""
        set(v) = prefs.edit().putString("startup", v).apply()

    init {
        val arr = JSONArray(prefs.getString("cameras", "[]"))
        for (i in 0 until arr.length()) cameras.add(Camera.fromJson(arr.getJSONObject(i)))
    }

    fun get(id: String?): Camera? = cameras.firstOrNull { it.id == id }

    fun upsert(cam: Camera) {
        val i = cameras.indexOfFirst { it.id == cam.id }
        if (i >= 0) cameras[i] = cam else cameras.add(cam)
        save()
    }

    fun remove(id: String) {
        cameras.removeAll { it.id == id }
        if (startupCameraId == id) startupCameraId = ""
        save()
    }

    fun move(id: String, delta: Int) {
        val i = cameras.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= cameras.size) return
        cameras.add(j, cameras.removeAt(i))
        save()
    }

    fun save() {
        val arr = JSONArray()
        cameras.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("cameras", arr.toString()).apply()
    }

    companion object {
        @Volatile private var instance: CameraStore? = null
        fun get(context: Context): CameraStore =
            instance ?: synchronized(this) { instance ?: CameraStore(context).also { instance = it } }
    }
}
