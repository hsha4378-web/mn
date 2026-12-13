package com.mn.milk.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaRecorder
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max

fun mediaDir(ctx: Context) = File(ctx.filesDir, "media").apply { mkdirs() }

object Images {
    /** Shrinks a camera photo to at most [maxSide] px, fixes rotation, saves as JPEG. */
    fun compress(src: File, dst: File, maxSide: Int = 1280, quality: Int = 70): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        if (bounds.outWidth <= 0) return false
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        val k = maxSide.toFloat() / max(bmp.width, bmp.height)
        val m = Matrix()
        if (k < 1f) m.postScale(k, k)
        val rot = when (ExifInterface(src.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rot != 0f) m.postRotate(rot)
        if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        dst.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        return true
    }

    fun decode(file: File, maxSide: Int): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0) return null
        var s = 1
        while (max(b.outWidth, b.outHeight) / (s * 2) >= maxSide) s *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
    }
}

class AudioRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null

    fun start(): Boolean {
        val f = File(mediaDir(ctx), "aud_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48000)
            r.setAudioSamplingRate(22050)
            r.setOutputFile(f.path)
            r.prepare()
            r.start()
            rec = r; file = f
            true
        } catch (e: Exception) {
            r.release(); f.delete(); false
        }
    }

    /** Returns the recorded file, or null if nothing usable was recorded. */
    fun stop(): File? {
        val r = rec ?: return null
        val f = file
        rec = null; file = null
        return try {
            r.stop(); f
        } catch (e: Exception) {
            f?.delete(); null
        } finally {
            r.release()
        }
    }
}

object Backup {
    fun export(ctx: Context, db: MilkDb, out: OutputStream) {
        val json = JSONObject()
        json.put("version", 1)
        json.put("cows", JSONArray().apply {
            db.cows().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("active", it.active)) }
        })
        val days = db.allDays()
        json.put("days", JSONArray().apply {
            days.forEach { d ->
                put(JSONObject()
                    .put("date", d.date).put("amAll", d.amAll).put("pmAll", d.pmAll).put("note", d.note)
                    .put("am", JSONObject().apply { d.am.forEach { (k, v) -> put(k.toString(), v) } })
                    .put("pm", JSONObject().apply { d.pm.forEach { (k, v) -> put(k.toString(), v) } })
                    .put("media", JSONArray().apply { d.media.forEach { put(JSONObject().put("type", it.type).put("file", it.file)) } }))
            }
        })
        val dir = mediaDir(ctx)
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json.toString().toByteArray())
            zip.closeEntry()
            for (d in days) for (m in d.media) {
                val f = File(dir, m.file)
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry("media/${m.file}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Replaces every cow, record, photo and voice note with the backup's contents. */
    fun import(ctx: Context, db: MilkDb, input: InputStream) {
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var text: String? = null
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                when {
                    e.name == "data.json" -> text = z.readBytes().toString(Charsets.UTF_8)
                    e.name.startsWith("media/") -> {
                        val name = File(e.name).name
                        if (name.isNotBlank()) File(tmp, name).outputStream().use { z.copyTo(it) }
                    }
                }
            }
        }
        val json = JSONObject(text ?: error("data.json missing"))
        fun nums(o: JSONObject?): Map<Long, Double> =
            o?.keys()?.asSequence()?.associate { it.toLong() to o.getDouble(it) } ?: emptyMap()
        val cows = json.getJSONArray("cows")
        val days = json.getJSONArray("days")
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            db.clearAll()
            for (i in 0 until cows.length()) cows.getJSONObject(i).let {
                db.addCow(it.getString("name"), it.getLong("id"), it.optBoolean("active", true))
            }
            for (i in 0 until days.length()) days.getJSONObject(i).let { d ->
                val date = d.getString("date")
                val media = d.optJSONArray("media") ?: JSONArray()
                db.saveDay(DayRecord(
                    date, nums(d.optJSONObject("am")), nums(d.optJSONObject("pm")),
                    d.optDouble("amAll", 0.0), d.optDouble("pmAll", 0.0), d.optString("note", ""),
                    (0 until media.length()).map { j -> media.getJSONObject(j).let { Media(0, date, it.getString("type"), File(it.getString("file")).name) } },
                ))
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        val dir = mediaDir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        tmp.listFiles()?.forEach { f -> if (!f.renameTo(File(dir, f.name))) f.copyTo(File(dir, f.name), true) }
        tmp.deleteRecursively()
    }
}
