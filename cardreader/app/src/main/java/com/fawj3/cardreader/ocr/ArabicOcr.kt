package com.fawj3.cardreader.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Offline Arabic-script OCR (Tesseract 5, `ara` best model bundled in assets). */
class ArabicOcr(ctx: Context) : AutoCloseable {
    private val api = TessBaseAPI()
    val ready: Boolean

    init {
        val dir = File(ctx.filesDir, "tess")
        val data = File(dir, "tessdata/ara.traineddata")
        if (!data.exists() || data.length() < 1_000_000) {
            data.parentFile?.mkdirs()
            ctx.assets.open("tessdata/ara.traineddata").use { i -> data.outputStream().use { i.copyTo(it) } }
        }
        ready = api.init(dir.path, "ara", TessBaseAPI.OEM_LSTM_ONLY)
        if (ready) {
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
            api.setVariable("preserve_interword_spaces", "1")
        }
    }

    /** One text line (a name-value crop). */
    @Synchronized fun readLine(bmp: Bitmap): String {
        if (!ready) return ""
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_LINE
        api.setImage(bmp)
        val t = api.utF8Text ?: ""
        api.clear()
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
        return t.replace('\n', ' ').trim()
    }

    @Synchronized fun read(bmp: Bitmap): String {
        if (!ready) return ""
        api.setImage(bmp)
        val t = api.utF8Text ?: ""
        api.clear()
        return t
    }

    override fun close() { try { api.recycle() } catch (_: Throwable) {} }
}
