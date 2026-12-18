package com.fawj3.cardreader.ocr

import android.graphics.Bitmap
import com.fawj3.cardreader.core.Box
import com.fawj3.cardreader.core.OcrLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** ML Kit Text Recognition v2 – bundled Latin model, fully on-device. Used for MRZ, dates, NID, family number. */
class LatinOcr : AutoCloseable {
    private val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun lines(bmp: Bitmap, rotation: Int = 0): List<OcrLine> {
        val r = rec.process(InputImage.fromBitmap(bmp, rotation)).await()
        val out = ArrayList<OcrLine>()
        for (b in r.textBlocks) for (l in b.lines) {
            val bb = l.boundingBox ?: continue
            out += OcrLine(l.text, Box(bb.left, bb.top, bb.right, bb.bottom))
        }
        return out
    }

    override fun close() = rec.close()
}
