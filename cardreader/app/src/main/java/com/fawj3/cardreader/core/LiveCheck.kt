package com.fawj3.cardreader.core

/**
 * v4 capture hints, computed on a small (~360 px) preview frame: the card must fill ≥ 70 % of the
 * guide frame with 4 edges found, be sharp (variance of the Laplacian), without strong glare and
 * with enough light. Auto-capture fires when everything passes for ~0.7 s.
 */
object LiveCheck {
    const val MIN_FILL = 0.70
    const val MIN_SHARP = 35.0
    const val MAX_GLARE = 0.015
    const val MIN_LIGHT = 70.0
    const val HOLD_MS = 700L

    enum class Hint(val ku: String) {
        NO_CARD("لێواری کارتەکە دیار نییە — کارتەکە بخە ناو چوارچێوەکە"),
        SMALL("کارتەکە نزیکتر بکەرەوە (٧٠٪ی چوارچێوەکە پڕ بکاتەوە)"),
        BLUR("وێنەکە لێڵە — مۆبایلەکە جێگیر ڕابگرە"),
        GLARE("درەوشانەوە هەیە — گۆشەی مۆبایلەکە بگۆڕە"),
        DARK("ڕووناکی کەمە — چرا هەڵبکە یان شوێنێکی ڕووناکتر"),
    }

    data class Result(val fill: Double, val sharp: Double, val glare: Double, val light: Double, val quad: Quad?, val hints: List<Hint>) {
        val ok get() = hints.isEmpty()
    }

    fun check(px: IntArray, w: Int, h: Int, frame: Box): Result {
        val f = Box(frame.x0.coerceIn(0, w - 1), frame.y0.coerceIn(0, h - 1), frame.x1.coerceIn(1, w), frame.y1.coerceIn(1, h))
        // light + glare inside the frame
        var sum = 0.0; var bright = 0; var n = 0
        val gray = FloatArray(w * h)
        for (i in px.indices) { val c = px[i]; gray[i] = 0.299f * (c shr 16 and 255) + 0.587f * (c shr 8 and 255) + 0.114f * (c and 255) }
        for (y in f.y0 until f.y1) for (x in f.x0 until f.x1) {
            val g = gray[y * w + x]; sum += g; n++
            if (g > 248) bright++
        }
        val light = if (n == 0) 0.0 else sum / n
        val glare = if (n == 0) 0.0 else bright.toDouble() / n
        // sharpness: variance of the 4-neighbour Laplacian inside the frame
        var s1 = 0.0; var s2 = 0.0; var m = 0
        for (y in maxOf(1, f.y0) until minOf(h - 1, f.y1)) for (x in maxOf(1, f.x0) until minOf(w - 1, f.x1)) {
            val i = y * w + x
            val l = (gray[i - 1] + gray[i + 1] + gray[i - w] + gray[i + w] - 4 * gray[i]).toDouble()
            s1 += l; s2 += l * l; m++
        }
        val sharp = if (m == 0) 0.0 else s2 / m - (s1 / m) * (s1 / m)
        // the card: largest colour quad whose centre is inside the frame
        val quad = CardDetector.detect(px, w, h).filter { q -> q.bounds.let { it.cx in f.x0..f.x1 && it.cy in f.y0..f.y1 } }
            .maxByOrNull { it.bounds.w.toLong() * it.bounds.h }
        val fill = quad?.let { q -> q.bounds.let { b -> (minOf(b.x1, f.x1) - maxOf(b.x0, f.x0)).coerceAtLeast(0).toDouble() *
            (minOf(b.y1, f.y1) - maxOf(b.y0, f.y0)).coerceAtLeast(0) / (f.w.toDouble() * f.h) } } ?: 0.0
        val hints = buildList {
            if (quad == null) add(Hint.NO_CARD) else if (fill < MIN_FILL) add(Hint.SMALL)
            if (light < MIN_LIGHT) add(Hint.DARK)
            if (glare > MAX_GLARE) add(Hint.GLARE)
            if (sharp < MIN_SHARP) add(Hint.BLUR)
        }
        return Result(fill, sharp, glare, light, quad, hints)
    }

    /**
     * The on-screen guide (centred, [widthFrac] of the view width, ISO card aspect) in the coordinates of an
     * analysis image shown with FILL_CENTER in a view of [viewW]×[viewH].
     */
    fun frameInImage(imgW: Int, imgH: Int, viewW: Int, viewH: Int, widthFrac: Double = 0.9): Box {
        if (viewW <= 0 || viewH <= 0) { val cw = imgW * widthFrac; val ch = cw / 1.586
            return Box(((imgW - cw) / 2).toInt(), ((imgH - ch) / 2).toInt(), ((imgW + cw) / 2).toInt(), ((imgH + ch) / 2).toInt()) }
        val scale = maxOf(viewW.toDouble() / imgW, viewH.toDouble() / imgH)
        val cw = viewW * widthFrac / scale; val ch = cw / 1.586
        return Box(((imgW - cw) / 2).toInt(), ((imgH - ch) / 2).toInt(), ((imgW + cw) / 2).toInt(), ((imgH + ch) / 2).toInt())
    }
}
