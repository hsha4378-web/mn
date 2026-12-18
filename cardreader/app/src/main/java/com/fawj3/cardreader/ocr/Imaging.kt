package com.fawj3.cardreader.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import com.fawj3.cardreader.core.Box
import java.io.File
import java.io.FileOutputStream

object Imaging {
    const val PAGE_WIDTH = 2200

    /**
     * Flat-field normalisation (the fix for coloured / blue card backgrounds and photo shadows):
     * grayscale → divide by a heavy blur of itself → ×238. The blur is computed on a 1/8 copy
     * and sampled bilinearly, so it costs almost nothing extra and no big float buffers.
     * Works in place on a mutable bitmap.
     */
    fun normalize(bmp: Bitmap, blurFrac: Double = 0.0) {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            px[i] = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
        }
        // blur radius ≈ 3 passes of r=3 on a 1/f copy; for cards use ≈ 3 % of the width
        val f = if (blurFrac > 0) maxOf(2, (blurFrac * w / 4.2).toInt()) else 8
        val sw = (w + f - 1) / f; val sh = (h + f - 1) / f
        var small = FloatArray(sw * sh)
        val cnt = IntArray(sw * sh)
        for (y in 0 until h) { val sy = y / f; for (x in 0 until w) { val k = sy * sw + x / f; small[k] += px[y * w + x].toFloat(); cnt[k]++ } }
        for (k in small.indices) small[k] /= maxOf(1, cnt[k])
        repeat(2) { small = boxBlur(small, sw, sh, 3) }
        for (y in 0 until h) {
            val fy = (y + 0.5f) / f - 0.5f
            val y0 = fy.toInt().coerceIn(0, sh - 1); val y1 = (y0 + 1).coerceAtMost(sh - 1); val ty = (fy - y0).coerceIn(0f, 1f)
            for (x in 0 until w) {
                val fx = (x + 0.5f) / f - 0.5f
                val x0 = fx.toInt().coerceIn(0, sw - 1); val x1 = (x0 + 1).coerceAtMost(sw - 1); val tx = (fx - x0).coerceIn(0f, 1f)
                val a = small[y0 * sw + x0] * (1 - tx) + small[y0 * sw + x1] * tx
                val b = small[y1 * sw + x0] * (1 - tx) + small[y1 * sw + x1] * tx
                val bg = a * (1 - ty) + b * ty
                val v = (px[y * w + x] / (bg + 1f) * 238f).toInt().coerceIn(0, 255)
                px[y * w + x] = Color.rgb(v, v, v)
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun boxBlur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val t = FloatArray(w * h); val o = FloatArray(w * h)
        for (y in 0 until h) { var acc = 0f; var n = 0; val row = y * w
            for (x in -r until w) { val a = x + r; val b = x - r - 1
                if (a < w) { acc += src[row + a]; n++ }; if (b >= 0) { acc -= src[row + b]; n-- }
                if (x >= 0) t[row + x] = acc / n } }
        for (x in 0 until w) { var acc = 0f; var n = 0
            for (y in -r until h) { val a = y + r; val b = y - r - 1
                if (a < h) { acc += t[a * w + x]; n++ }; if (b >= 0) { acc -= t[b * w + x]; n-- }
                if (y >= 0) o[y * w + x] = acc / n } }
        return o
    }

    /** Grey contrast stretch (1st–99th percentile → 0–255) + light unsharp mask; never binarised (Arabic dots survive). */
    fun stretchAndSharpen(bmp: Bitmap) {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
        val g = IntArray(w * h) { (((px[it] shr 16) and 255) * 299 + ((px[it] shr 8) and 255) * 587 + (px[it] and 255) * 114) / 1000 }
        val hist = IntArray(256); g.forEach { hist[it]++ }
        var lo = 0; var acc = 0; while (lo < 255 && acc + hist[lo] < g.size / 100) { acc += hist[lo]; lo++ }
        var hi = 255; acc = 0; while (hi > lo + 1 && acc + hist[hi] < g.size / 100) { acc += hist[hi]; hi-- }
        val span = maxOf(1, hi - lo)
        for (i in g.indices) g[i] = ((g[i] - lo) * 255 / span).coerceIn(0, 255)
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0; var n = 0
            for (dy in -1..1) for (dx in -1..1) { val yy = y + dy; val xx = x + dx; if (yy in 0 until h && xx in 0 until w) { sum += g[yy * w + xx]; n++ } }
            val v = (g[y * w + x] + 0.6 * (g[y * w + x] - sum / n)).toInt().coerceIn(0, 255)
            out[y * w + x] = Color.rgb(v, v, v)
        }
        bmp.setPixels(out, 0, w, 0, 0, w, h)
    }

    /** Crop → scaled so its height is at least [minH] px (text ≥ 40 px) → stretched and sharpened. */
    fun fieldCrop(card: Bitmap, box: Box, minH: Int = 110): Bitmap {
        val c = crop(card, box)
        val s = maxOf(1f, minH.toFloat() / c.height)
        val out = if (s > 1f) Bitmap.createScaledBitmap(c, (c.width * s).toInt(), (c.height * s).toInt(), true).also { c.recycle() } else c
        val m = if (out.isMutable) out else out.copy(Bitmap.Config.ARGB_8888, true).also { out.recycle() }
        stretchAndSharpen(m)
        return m
    }

    /** Stacks field crops vertically, each under a Latin tag such as `[NAME]` (what Gemini sees). */
    fun stackLabelled(parts: List<Pair<String, Bitmap>>, width: Int = 900): Bitmap {
        val tagH = 34
        val scaled = parts.map { (t, b) -> t to Bitmap.createScaledBitmap(b, width, maxOf(1, b.height * width / b.width), true) }
        val out = Bitmap.createBitmap(width, scaled.sumOf { it.second.height + tagH }, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 0, 0); textSize = 26f; typeface = android.graphics.Typeface.MONOSPACE }
        var y = 0
        for ((t, b) in scaled) {
            cv.drawText("[$t]", 6f, y + 27f, paint); y += tagH
            cv.drawBitmap(b, 0f, y.toFloat(), null); y += b.height
            b.recycle()
        }
        return out
    }

    fun fromPixels(px: IntArray, w: Int, h: Int): Bitmap = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)

    fun scale(b: Bitmap, f: Float): Bitmap = Bitmap.createScaledBitmap(b, maxOf(1, (b.width * f).toInt()), maxOf(1, (b.height * f).toInt()), true)

    fun pdfPageCount(file: File): Int = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { it.pageCount }
    }

    /** Renders one PDF page to a white-backed ARGB bitmap [width] px wide. */
    fun renderPdfPage(file: File, index: Int, width: Int = PAGE_WIDTH): Bitmap =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(index).use { p ->
                    val h = (width.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    bmp
                }
            }
        }

    /** Decodes a photo, applies EXIF rotation and scales the long side to fit [maxW] width (page-like). */
    fun decodePhoto(file: File, maxW: Int = PAGE_WIDTH): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxW) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true })
            ?: error("cannot decode image")
        val rot = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
        }
        val rotated = if (rot != 0) rotate(raw, rot).also { raw.recycle() } else raw
        val s = minOf(1f, maxW.toFloat() / maxOf(rotated.width, rotated.height))
        val out = if (s < 1f) Bitmap.createScaledBitmap(rotated, (rotated.width * s).toInt(), (rotated.height * s).toInt(), true).also { rotated.recycle() } else rotated
        return if (out.isMutable && out.config == Bitmap.Config.ARGB_8888) out else out.copy(Bitmap.Config.ARGB_8888, true).also { out.recycle() }
    }

    fun rotate(b: Bitmap, deg: Int): Bitmap =
        if (deg % 360 == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
            .let { if (it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }

    fun crop(src: Bitmap, box: Box, maxW: Int = 0, minScale: Float = 1f, maxScale: Float = 3f): Bitmap {
        val x0 = box.x0.coerceIn(0, src.width - 1); val y0 = box.y0.coerceIn(0, src.height - 1)
        val w = (box.x1.coerceAtMost(src.width) - x0).coerceAtLeast(1); val h = (box.y1.coerceAtMost(src.height) - y0).coerceAtLeast(1)
        val s = if (maxW > 0) (maxW.toFloat() / w).coerceIn(minScale, maxScale) else 1f
        val out = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, android.graphics.Rect(x0, y0, x0 + w, y0 + h), android.graphics.Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun saveJpeg(b: Bitmap, f: File, q: Int = 85) {
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        FileOutputStream(tmp).use { b.compress(Bitmap.CompressFormat.JPEG, q, it) }
        tmp.renameTo(f)
    }

    fun thumb(f: File, maxW: Int): Bitmap? {
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (o.outWidth / (s * 2) >= maxW) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }
}
