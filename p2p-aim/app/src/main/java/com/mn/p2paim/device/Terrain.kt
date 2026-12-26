package com.mn.p2paim.device

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import com.mn.p2paim.core.Geo
import com.mn.p2paim.core.LatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.*

/** Ground elevation from the open "Terrain Tiles" data set on AWS (about 30 m detail), kept for offline use. */
class Terrain(context: Context) {
    private val dir = File(context.filesDir, "terrain").apply { mkdirs() }
    private val memory = LruCache<String, FloatArray>(12)
    private val lock = Mutex()

    /** Metres above sea level, or null when the data is not on the phone and there is no internet. */
    suspend fun elevation(p: LatLon): Double? = withContext(Dispatchers.IO) {
        lock.withLock { runCatching { sample(p) }.getOrNull() }
    }

    suspend fun along(a: LatLon, b: LatLon, n: Int): DoubleArray? = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { DoubleArray(n) { sample(Geo.between(a, b, it / (n - 1.0))) } }.getOrNull()
        }
    }

    private fun sample(p: LatLon): Double {
        val size = 256.0 * (1 shl ZOOM)
        val la = Math.toRadians(p.lat)
        val x = (p.lon + 180) / 360 * size - 0.5
        val y = (1 - ln(tan(la) + 1 / cos(la)) / PI) / 2 * size - 0.5
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        return (pixel(x0, y0) * (1 - fx) + pixel(x0 + 1, y0) * fx) * (1 - fy) +
            (pixel(x0, y0 + 1) * (1 - fx) + pixel(x0 + 1, y0 + 1) * fx) * fy
    }

    private fun pixel(x: Int, y: Int) = tile(x shr 8, y shr 8)[(y and 255) * 256 + (x and 255)].toDouble()

    private fun tile(x: Int, y: Int): FloatArray {
        val key = "${ZOOM}_${x}_$y"
        memory.get(key)?.let { return it }
        val file = File(dir, "$key.png")
        val bytes = if (file.exists()) file.readBytes() else {
            val c = URL("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/$ZOOM/$x/$y.png")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            try {
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (bmp == null || bmp.width != 256 || bmp.height != 256) {
            file.delete()
            throw IOException("bad tile")
        }
        val px = IntArray(256 * 256)
        bmp.getPixels(px, 0, 256, 0, 0, 256, 256)
        if (!file.exists()) {
            val part = File(dir, "$key.part")
            part.writeBytes(bytes)
            part.renameTo(file)
        }
        val h = FloatArray(px.size) {
            val c = px[it]
            (c shr 16 and 255) * 256f + (c shr 8 and 255) + (c and 255) / 256f - 32768f
        }
        memory.put(key, h)
        return h
    }

    private companion object { const val ZOOM = 12 }
}
