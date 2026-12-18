package com.fawj3.cardreader.ocr

import android.content.Context
import android.graphics.Bitmap
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.Files

/**
 * One page: render → keep a colour JPEG for exports/thumbnails → flat-field normalise →
 * ML Kit (Latin) → find backs/fronts → crop the name block of each front → Tesseract (Arabic).
 * If nothing is found the page is retried rotated (photos taken sideways / upside down).
 */
class PageProcessor(private val ctx: Context) : AutoCloseable {
    private val latin = LatinOcr()
    private var arabicOcr: ArabicOcr? = null
    private val arabic: ArabicOcr get() = arabicOcr ?: ArabicOcr(ctx).also { arabicOcr = it }

    suspend fun process(jobId: Long, page: Int, source: () -> Bitmap): PageResult {
        var bmp = source()
        try {
            Imaging.saveJpeg(bmp, Files.pageImage(ctx, jobId, page))
            Imaging.normalize(bmp)
            var lines = latin.lines(bmp)
            var res = PageAnalyzer.analyze(lines, bmp.width, bmp.height, page)
            var rot = 0
            if (res.backs.isEmpty() && res.fronts.isEmpty()) {
                for (deg in listOf(90, 270, 180)) {
                    val r = Imaging.rotate(bmp, deg)
                    val l2 = latin.lines(r)
                    val res2 = PageAnalyzer.analyze(l2, r.width, r.height, page)
                    if (res2.backs.isNotEmpty() || res2.fronts.isNotEmpty()) {
                        bmp.recycle(); bmp = r; lines = l2; res = res2; rot = deg
                        // the colour page image must match the boxes
                        Imaging.thumb(Files.pageImage(ctx, jobId, page), 99999)?.let { c ->
                            Imaging.rotate(c, deg).let { rc -> Imaging.saveJpeg(rc, Files.pageImage(ctx, jobId, page)); rc.recycle() }
                            c.recycle()
                        }
                        break
                    } else r.recycle()
                }
            }
            val fronts = res.fronts.map { f ->
                val crop = Imaging.crop(bmp, f.nameBox, maxW = 1100, minScale = 1f, maxScale = 3f)
                Imaging.saveJpeg(crop, Files.nameCrop(ctx, jobId, page, f.nid), 90)
                val text = try { arabic.read(crop) } catch (_: Throwable) { "" }
                crop.recycle()
                f.copy(names = CardText.parseFront(text, "tesseract"), rawText = text)
            }
            return res.copy(fronts = fronts, rotation = rot)
        } finally {
            bmp.recycle()
        }
    }

    override fun close() { latin.close(); arabicOcr?.close() }
}
