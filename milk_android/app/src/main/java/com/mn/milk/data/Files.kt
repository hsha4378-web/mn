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

    /** Copies a picked image (gallery or camera) into the media folder, shrunk; returns its file name. */
    fun saveFromUri(ctx: Context, uri: android.net.Uri, prefix: String = "img"): String? {
        val tmp = File(ctx.cacheDir, "pick.tmp")
        return try {
            ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } ?: return null
            val out = File(mediaDir(ctx), "${prefix}_${System.currentTimeMillis()}.jpg")
            if (compress(tmp, out)) out.name else null
        } catch (e: Exception) {
            null
        } finally {
            tmp.delete()
        }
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
    private fun JSONObject.str(k: String) = optString(k, "")

    fun export(ctx: Context, db: MilkDb, out: OutputStream) {
        val json = JSONObject().put("version", 5)
        json.put("cows", JSONArray().apply {
            db.cows().forEach {
                put(JSONObject().put("id", it.id).put("name", it.name).put("active", it.active).put("tag", it.tag)
                    .put("birth", it.birth).put("mother", it.mother).put("status", it.status.name).put("photo", it.photo).put("note", it.note).put("calvings0", it.calvings0))
            }
        })
        json.put("days", JSONArray().apply {
            db.allDays().forEach { d ->
                put(JSONObject()
                    .put("date", d.date).put("amAll", d.amAll).put("pmAll", d.pmAll).put("note", d.note)
                    .put("feed", JSONObject().apply { d.feed.forEach { (k, v) -> put(k.toString(), v) } })
                    .put("am", JSONObject().apply { d.am.forEach { (k, v) -> put(k.toString(), v) } })
                    .put("pm", JSONObject().apply { d.pm.forEach { (k, v) -> put(k.toString(), v) } })
                    .put("media", JSONArray().apply { d.media.forEach { put(JSONObject().put("type", it.type).put("file", it.file)) } }))
            }
        })
        json.put("health", JSONArray().apply {
            db.health().forEach {
                put(JSONObject().put("cowId", it.cowId).put("date", it.date).put("type", it.type.name).put("title", it.title)
                    .put("medicine", it.medicine).put("cost", it.cost).put("vet", it.vet).put("withdrawUntil", it.withdrawUntil)
                    .put("nextDue", it.nextDue).put("healed", it.healed).put("note", it.note))
            }
        })
        json.put("stockItems", JSONArray().apply {
            db.stockItems().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("unit", it.unit).put("cat", it.cat.name)) }
        })
        json.put("stockMoves", JSONArray().apply {
            db.stockMoves().forEach {
                put(JSONObject().put("itemId", it.itemId).put("date", it.date).put("qty", it.qty).put("cost", it.cost)
                    .put("kind", it.kind.name).put("note", it.note))
            }
        })
        json.put("buyers", JSONArray().apply { db.buyers().forEach { put(it) } })
        json.put("milkAdj", JSONArray().apply {
            db.milkAdjs().forEach { put(JSONObject().put("date", it.date).put("liters", it.liters).put("note", it.note)) }
        })
        json.put("breeding", JSONArray().apply {
            db.breeding().forEach { put(JSONObject().put("cowId", it.cowId).put("date", it.date).put("type", it.type.name).put("note", it.note).put("result", it.result.name)) }
        })
        json.put("expenses", JSONArray().apply {
            db.expenses().forEach {
                put(JSONObject().put("date", it.date).put("cat", it.cat.name).put("amount", it.amount).put("qty", it.qty)
                    .put("unit", it.unit).put("note", it.note).put("photo", it.photo))
            }
        })
        json.put("sales", JSONArray().apply {
            db.sales().forEach {
                put(JSONObject().put("date", it.date).put("buyer", it.buyer).put("liters", it.liters).put("price", it.price)
                    .put("paid", it.paid).put("note", it.note))
            }
        })
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json.toString().toByteArray())
            zip.closeEntry()
            mediaDir(ctx).listFiles()?.filter { it.isFile }?.forEach { f ->
                zip.putNextEntry(ZipEntry("media/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Replaces all data with the backup's contents. Reads versions 1 to 5 backups. */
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
        fun each(key: String, f: (JSONObject) -> Unit) {
            val a = json.optJSONArray(key) ?: return
            for (i in 0 until a.length()) f(a.getJSONObject(i))
        }
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            db.clearAll()
            each("cows") {
                db.saveCow(Cow(it.getLong("id"), it.getString("name"), it.optBoolean("active", true), it.str("tag"), it.str("birth"),
                    it.str("mother"), enumOr(it.str("status"), CowStatus.MILKING), File(it.str("photo")).name, it.str("note"), it.optInt("calvings0", 0)), keepId = true)
            }
            each("stockItems") {
                db.saveStockItem(StockItem(it.getLong("id"), it.getString("name"), it.str("unit").ifBlank { "کیلۆ" }, enumOr(it.str("cat"), ExpenseCat.FEED)), keepId = true)
            }
            each("stockMoves") {
                db.saveStockMove(StockMove(0, it.getLong("itemId"), it.getString("date"), it.optDouble("qty", 0.0), it.optDouble("cost", 0.0),
                    enumOr(it.str("kind"), MoveKind.BUY), it.str("note")))
            }
            json.optJSONArray("buyers")?.let { a -> for (i in 0 until a.length()) db.addBuyer(a.getString(i)) }
            each("milkAdj") { db.saveMilkAdj(MilkAdj(0, it.getString("date"), it.optDouble("liters", 0.0), it.str("note"))) }
            each("days") { d ->
                val date = d.getString("date")
                val media = d.optJSONArray("media") ?: JSONArray()
                db.saveDay(DayRecord(
                    date, nums(d.optJSONObject("am")), nums(d.optJSONObject("pm")),
                    d.optDouble("amAll", 0.0), d.optDouble("pmAll", 0.0), d.str("note"),
                    (0 until media.length()).map { j -> media.getJSONObject(j).let { Media(0, date, it.getString("type"), File(it.getString("file")).name) } },
                    nums(d.optJSONObject("feed")),
                ))
            }
            each("health") {
                db.saveHealth(Health(0, it.getLong("cowId"), it.getString("date"), enumOr(it.str("type"), HealthType.SICK), it.str("title"),
                    it.str("medicine"), it.optDouble("cost", 0.0), it.str("vet"), it.str("withdrawUntil"), it.str("nextDue"),
                    it.optBoolean("healed", false), it.str("note")))
            }
            each("breeding") { db.saveBreeding(Breeding(0, it.getLong("cowId"), it.getString("date"), enumOr(it.str("type"), BreedType.INSEM), it.str("note"), enumOr(it.str("result"), InsemResult.PENDING))) }
            each("expenses") {
                db.saveExpense(Expense(0, it.getString("date"), enumOr(it.str("cat"), ExpenseCat.OTHER), it.optDouble("amount", 0.0),
                    it.optDouble("qty", 0.0), it.str("unit"), it.str("note"), File(it.str("photo")).name))
            }
            each("sales") {
                db.saveSale(Sale(0, it.getString("date"), it.str("buyer"), it.optDouble("liters", 0.0), it.optDouble("price", 0.0),
                    it.optDouble("paid", 0.0), it.str("note")))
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
