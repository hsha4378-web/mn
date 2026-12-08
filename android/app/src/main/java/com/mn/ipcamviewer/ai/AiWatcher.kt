package com.mn.ipcamviewer.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * AI for one camera. Every second (while live): looks for people and vehicles in a small copy of the
 * frame; for each new one saves a picture and an event; for vehicles grabs the full-resolution frame and
 * reads the plate (on the phone, and optionally online for make / model / colour).
 */
class AiWatcher(
    private val context: Context,
    private val cameraId: () -> String,
    private val cameraName: () -> String,
    /** grabs the current frame at the given size on the UI thread (null if no picture) */
    private val grab: (w: Int, h: Int) -> Bitmap?,
    private val videoSize: () -> Pair<Int, Int>,
    /** boxes to draw over the video, 0..1 coordinates */
    private val onBoxes: (List<Pair<Box, String>>) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val tracker = Tracker()
    @Volatile private var busy = false
    private val store get() = AiEventStore.get(context)

    fun reset() { tracker.clear(); main.post { onBoxes(emptyList()) } }

    /** call on the UI thread, about once a second */
    fun tick() {
        if (busy) return
        val (vw, vh) = videoSize()
        val sw = 640
        val sh = if (vw > 0 && vh > 0) (sw * vh / vw) else 360
        val small = grab(sw, sh) ?: return
        busy = true
        EXEC.execute {
            try { analyse(small) } catch (e: Throwable) { Log.w("AiWatcher", "analyse", e) } finally { busy = false }
        }
    }

    private fun analyse(small: Bitmap) {
        val vision = Vision.get(context)
        val found = vision.detect(small).map { f ->
            f.kind to (f.label to Box(
                f.box.left / small.width, f.box.top / small.height, f.box.right / small.width, f.box.bottom / small.height,
            ).clamp())
        }
        val now = System.currentTimeMillis()
        val tracks = tracker.update(found, now)
        main.post {
            onBoxes(tracks.map { (t, _) -> t.box to (if (t.plate.isNotEmpty()) "${t.label} ${t.plate}" else t.label) })
        }
        val (vw, vh) = videoSize()
        // full-resolution frame only when needed: a new object, or a vehicle whose plate is not read yet
        val needFull = tracks.filter { (t, isNew) ->
            isNew || (t.kind == Kind.VEHICLE && t.plate.isEmpty() && t.plateTries < MAX_PLATE_TRIES)
        }
        if (needFull.isEmpty()) return
        val full = grabFullOnMain(vw, vh) ?: small
        for ((t, isNew) in needFull) {
            val crop = crop(full, t.box, if (t.kind == Kind.PERSON) 0.1f else 0.05f) ?: continue
            if (isNew) newEvent(t, crop)
            if (t.kind == Kind.VEHICLE && t.plate.isEmpty() && t.plateTries < MAX_PLATE_TRIES) readPlate(t, crop)
        }
    }

    private fun newEvent(t: Track, crop: Bitmap) {
        val e = AiEvent(cameraId = cameraId(), cameraName = cameraName(), kind = t.kind, label = t.label)
        if (t.kind == Kind.VEHICLE) e.color = colorOf(crop) ?: ""
        t.eventId = e.id
        saveJpeg(crop, e)
        store.add(e)
    }

    private fun readPlate(t: Track, crop: Bitmap) {
        t.plateTries++
        // plates are small: give the OCR a bigger picture when the vehicle is small in the frame
        val big = if (crop.width < 900) Bitmap.createScaledBitmap(crop, crop.width * 2, crop.height * 2, true) else crop
        var plate = runCatching { Vision.get(context).readPlate(big) }.getOrNull()
        var source = "device"
        var cloud: PlateCloud.Result? = null
        val token = AiSettings.cloudToken(context)
        // online: once per vehicle, when the vehicle is big enough for a plate to be readable
        if (token.isNotEmpty() && !t.cloudDone && (plate != null || t.plateTries >= 2) && crop.width >= 160) {
            t.cloudDone = true
            cloud = runCatching { PlateCloud.recognize(token, jpeg(crop, 90), AiSettings.region(context)) }
                .onFailure { Log.w("AiWatcher", "cloud", it) }.getOrNull()
            if (cloud != null && cloud.plate.isNotEmpty()) { plate = cloud.plate; source = "cloud" }
        }
        if (plate == null && cloud == null) return
        if (plate != null) t.plate = plate
        val id = t.eventId
        // the same plate seen again shortly: update the earlier event instead of keeping two
        val earlier = plate?.let { store.recentPlate(cameraId(), it, 30 * 60_000L) }
        if (earlier != null && earlier.id != id) {
            store.update(earlier.id) { it.lastSeen = System.currentTimeMillis() }
            store.delete(id)
            t.eventId = earlier.id
            return
        }
        store.update(id) { e ->
            if (plate != null) { e.plate = plate; e.plateSource = source }
            cloud?.let { c ->
                if (c.make.isNotEmpty()) e.make = c.make
                if (c.model.isNotEmpty()) e.model = c.model
                if (c.color.isNotEmpty()) e.color = c.color
            }
        }
        // keep the clearest picture: the one the plate was read from
        store.all().firstOrNull { it.id == id }?.let { saveJpeg(crop, it) }
    }

    private fun grabFullOnMain(w: Int, h: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        val lock = Object()
        var result: Bitmap? = null
        var done = false
        main.post {
            result = runCatching { grab(w, h) }.getOrNull()
            synchronized(lock) { done = true; lock.notifyAll() }
        }
        synchronized(lock) { if (!done) lock.wait(3000) }
        return result
    }

    private fun Box.clamp() = Box(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), b.coerceIn(0f, 1f))

    private fun crop(src: Bitmap, b: Box, pad: Float): Bitmap? {
        val pw = b.w * pad
        val ph = b.h * pad
        val r = Rect(
            ((b.l - pw) * src.width).toInt().coerceIn(0, src.width - 1),
            ((b.t - ph) * src.height).toInt().coerceIn(0, src.height - 1),
            ((b.r + pw) * src.width).toInt().coerceIn(1, src.width),
            ((b.b + ph) * src.height).toInt().coerceIn(1, src.height),
        )
        if (r.width() < 16 || r.height() < 16) return null
        return Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())
    }

    /** colour of the body: the middle of the vehicle, away from windows, tyres and road */
    private fun colorOf(car: Bitmap): String? {
        val x0 = car.width / 4
        val y0 = car.height * 2 / 5
        val w = max(1, car.width / 2)
        val h = max(1, min(car.height / 3, car.height - y0))
        val px = IntArray(w * h)
        car.getPixels(px, 0, w, x0, y0, w, h)
        return Colors.dominant(px)
    }

    private fun jpeg(b: Bitmap, q: Int): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()

    private fun saveJpeg(b: Bitmap, e: AiEvent) {
        // limit stored pictures to 1280 px on the long side
        val m = max(b.width, b.height)
        val s = if (m > 1280) Bitmap.createScaledBitmap(b, b.width * 1280 / m, b.height * 1280 / m, true) else b
        FileOutputStream(store.image(e)).use { s.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    companion object {
        /** one AI thread for all cameras: keeps the phone cool */
        private val EXEC = Executors.newSingleThreadExecutor()
        private const val MAX_PLATE_TRIES = 6
    }
}

object AiSettings {
    private fun prefs(c: Context) = c.getSharedPreferences("ipcam", Context.MODE_PRIVATE)
    fun cloudToken(c: Context) = prefs(c).getString("plate_token", "") ?: ""
    fun setCloudToken(c: Context, v: String) = prefs(c).edit().putString("plate_token", v.trim()).apply()
    /** Plate Recognizer region code, e.g. "iq" (Iraq) */
    fun region(c: Context) = prefs(c).getString("plate_region", "iq") ?: "iq"
    fun setRegion(c: Context, v: String) = prefs(c).edit().putString("plate_region", v.trim().lowercase()).apply()
}
