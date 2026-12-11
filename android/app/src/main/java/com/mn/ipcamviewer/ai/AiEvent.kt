package com.mn.ipcamviewer.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** One detection: a person or a vehicle (with plate / colour / make / model when known). */
data class AiEvent(
    val id: String = UUID.randomUUID().toString().take(12),
    val time: Long = System.currentTimeMillis(),
    var lastSeen: Long = time,
    val cameraId: String = "",
    val cameraName: String = "",
    val kind: Kind = Kind.PERSON,
    /** detector label: person, car, truck, bus, motorcycle */
    val label: String = "",
    var plate: String = "",
    var color: String = "",
    var make: String = "",
    var model: String = "",
    /** "device" = read on the phone ("cloud" only in detections saved by older versions) */
    var plateSource: String = "",
    /** "black" = the plate is on the black list */
    var listed: String = "",
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("time", time); put("lastSeen", lastSeen); put("cameraId", cameraId); put("cameraName", cameraName)
        put("kind", kind.name); put("label", label); put("plate", plate); put("color", color); put("make", make)
        put("model", model); put("plateSource", plateSource)
        put("listed", listed)
    }

    companion object {
        fun fromJson(o: JSONObject) = AiEvent(
            id = o.optString("id"), time = o.optLong("time"), lastSeen = o.optLong("lastSeen", o.optLong("time")),
            cameraId = o.optString("cameraId"), cameraName = o.optString("cameraName"),
            kind = runCatching { Kind.valueOf(o.optString("kind")) }.getOrDefault(Kind.PERSON),
            label = o.optString("label"), plate = o.optString("plate"), color = o.optString("color"),
            make = o.optString("make"), model = o.optString("model"), plateSource = o.optString("plateSource"),
            listed = o.optString("listed"),
        )
    }
}

/** Detections log, kept in the app's private storage: events.json + one picture per event. */
class AiEventStore private constructor(context: Context) {
    val dir = File(context.filesDir, "ai").apply { mkdirs() }
    private val imgDir = File(dir, "img").apply { mkdirs() }
    private val file = File(dir, "events.json")
    private val events = mutableListOf<AiEvent>() // newest first
    private val writer = Executors.newSingleThreadExecutor()
    private val listeners = mutableSetOf<() -> Unit>()

    init {
        runCatching {
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) events.add(AiEvent.fromJson(arr.getJSONObject(i)))
        }
    }

    fun image(e: AiEvent) = File(imgDir, "${e.id}.jpg")

    @Synchronized fun all(): List<AiEvent> = events.map { it.copy() }

    @Synchronized fun add(e: AiEvent) {
        events.add(0, e)
        while (events.size > MAX) image(events.removeAt(events.size - 1)).delete()
        changed()
    }

    @Synchronized fun update(id: String, block: (AiEvent) -> Unit) {
        events.firstOrNull { it.id == id }?.let { block(it); changed() }
    }

    /** the latest event of this camera with the same plate within [withinMs], to merge repeated sightings */
    @Synchronized fun recentPlate(cameraId: String, plate: String, withinMs: Long): AiEvent? {
        val k = Plates.key(plate)
        val now = System.currentTimeMillis()
        return events.firstOrNull { it.cameraId == cameraId && it.plate.isNotEmpty() && Plates.key(it.plate) == k && now - it.lastSeen < withinMs }
    }

    @Synchronized fun delete(id: String) {
        events.removeAll { it.id == id }
        File(imgDir, "$id.jpg").delete()
        changed()
    }

    @Synchronized fun clear() {
        events.clear()
        imgDir.listFiles()?.forEach { it.delete() }
        changed()
    }

    fun addListener(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }

    private fun changed() {
        val json = JSONArray().apply { events.forEach { put(it.toJson()) } }.toString()
        writer.execute {
            val tmp = File(dir, "events.json.tmp")
            tmp.writeText(json)
            tmp.renameTo(file)
        }
        synchronized(listeners) { listeners.toList() }.forEach { it() }
    }

    companion object {
        const val MAX = 5000
        @Volatile private var instance: AiEventStore? = null
        fun get(context: Context): AiEventStore =
            instance ?: synchronized(this) { instance ?: AiEventStore(context.applicationContext).also { instance = it } }
    }
}
