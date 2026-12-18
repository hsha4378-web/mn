package com.fawj3.cardreader.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A normalized region `[x0,y0,x1,y1]` of the card rectangle (0..1). */
data class Region(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
    val cx get() = (x0 + x1) / 2
    val cy get() = (y0 + y1) / 2
    val w get() = x1 - x0
    val h get() = y1 - y0

    /** Pixel box on a card of [cw]×[ch], padded by [pad] of the box size (12 % by default). */
    fun toBox(cw: Int, ch: Int, pad: Double = 0.12, padRight: Double = pad): Box {
        val px = w * pad; val py = h * pad
        return Box(((x0 - px) * cw).toInt().coerceIn(0, cw), ((y0 - py) * ch).toInt().coerceIn(0, ch),
            ((x1 + w * padRight) * cw).toInt().coerceIn(0, cw), ((y1 + py) * ch).toInt().coerceIn(0, ch))
    }

    fun contains(x: Double, y: Double) = x in x0..x1 && y in y0..y1

    /**
     * Shifted by the anchor offset: the template's anchor [from] was found at [to] on the real card.
     * Only a shift — the warp to the card edges already fixes the scale, and scaling about a far
     * anchor would amplify small errors.
     */
    fun mapped(from: Region, to: Region): Region {
        val dx = (to.cx - from.cx).coerceIn(-0.08, 0.08); val dy = (to.cy - from.cy).coerceIn(-0.08, 0.08)
        return Region(x0 + dx, y0 + dy, x1 + dx, y1 + dy)
    }
}

/**
 * The card layout from `card_regions.json` (front and back of the Iraqi national ID).
 * Warped cards are 1600×1009 px (ID-1 aspect 1.585).
 */
object CardTemplate {
    const val W = 1600
    const val H = 1009

    val FRONT: Map<String, Region> = mapOf(
        "header_ignore" to Region(0.0, 0.0, 1.0, 0.2),
        "nid_front" to Region(0.4, 0.23, 0.78, 0.35),
        "photo_NEVER_SEND" to Region(0.03, 0.25, 0.33, 0.84),
        "doc_no_front" to Region(0.03, 0.85, 0.36, 0.97),
        "name" to Region(0.42, 0.36, 0.82, 0.44),
        "father" to Region(0.42, 0.44, 0.82, 0.51),
        "grandfather" to Region(0.42, 0.51, 0.82, 0.58),
        "surname_optional" to Region(0.42, 0.58, 0.82, 0.65),
        "mother" to Region(0.42, 0.65, 0.82, 0.72),
        "mother_father" to Region(0.42, 0.72, 0.82, 0.79),
        "sex" to Region(0.55, 0.79, 0.82, 0.86),
        "labels_ar_ku" to Region(0.82, 0.36, 0.97, 0.86),
    )
    val BACK: Map<String, Region> = mapOf(
        "issuer_ignore" to Region(0.08, 0.03, 0.97, 0.11),
        "issue_date" to Region(0.3, 0.11, 0.66, 0.18),
        "expiry_date" to Region(0.3, 0.18, 0.66, 0.25),
        "birth_place_ignore" to Region(0.08, 0.25, 0.66, 0.32),
        "birth_date" to Region(0.3, 0.32, 0.66, 0.39),
        "family_no" to Region(0.08, 0.39, 0.66, 0.47),
        "labels_ar_ku" to Region(0.66, 0.03, 0.97, 0.47),
        "security_stripe_ignore" to Region(0.0, 0.48, 1.0, 0.57),
        "MRZ_line1_docno_NID" to Region(0.03, 0.62, 0.97, 0.73),
        "MRZ_line2_birth_sex_expiry" to Region(0.03, 0.73, 0.97, 0.84),
        "MRZ_line3_name_latin" to Region(0.03, 0.84, 0.97, 0.96),
    )

    /** Name fields sent to OCR / Gemini, in card order, with the Latin tag drawn on the stacked crop. */
    val NAME_FIELDS = listOf("name" to "NAME", "father" to "FATHER", "grandfather" to "GRANDFATHER",
        "mother" to "MOTHER", "mother_father" to "MOTHER_FATHER")

    /** Where the MRZ text block sits on the template (anchor for the back). */
    val MRZ_BLOCK = Region(0.03, 0.62, 0.97, 0.96)
    /** Where the 12-digit number text sits on the template (anchor for the front). */
    val NID_TEXT = Region(0.42, 0.25, 0.84, 0.33)

    /** Card rectangle on the page from the MRZ text block: MRZ spans card x 0.03–0.97, y 0.62–0.96. */
    fun cardFromMrz(mrz: Box): Quad {
        val cw = mrz.w / 0.94; val ch = mrz.h / 0.34
        val x0 = mrz.x0 - 0.03 * cw; val y0 = mrz.y0 - 0.62 * ch
        return Quad.rect(x0, y0, x0 + cw, y0 + ch).grow(0.03)
    }

    /** Card rectangle on the page from the front's 12-digit number line. */
    fun cardFromNid(nid: Box): Quad {
        val cw = nid.w / NID_TEXT.w; val ch = cw / 1.585
        val x0 = nid.cx - NID_TEXT.cx * cw; val y0 = nid.cy - NID_TEXT.cy * ch
        return Quad.rect(x0, y0, x0 + cw, y0 + ch).grow(0.04)
    }

    /**
     * Template regions moved onto the real card, given where the anchor text was found
     * (MRZ block on the back, NID number on the front), in normalized card coordinates.
     */
    fun refine(regions: Map<String, Region>, anchorTemplate: Region, anchorFound: Region?): Map<String, Region> {
        if (anchorFound == null) return regions
        // only trust a plausible anchor (same place within ±15 % of the card)
        if (abs(anchorFound.cx - anchorTemplate.cx) > 0.15 || abs(anchorFound.cy - anchorTemplate.cy) > 0.15) return regions
        return regions.mapValues { (_, r) -> r.mapped(anchorTemplate, anchorFound) }
    }
}

data class Pt(val x: Double, val y: Double)

/** Four corners of a card on the page, clockwise from top-left (top edge = long side). */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val pts get() = listOf(tl, tr, br, bl)
    val width get() = (hypot(tr.x - tl.x, tr.y - tl.y) + hypot(br.x - bl.x, br.y - bl.y)) / 2
    val height get() = (hypot(bl.x - tl.x, bl.y - tl.y) + hypot(br.x - tr.x, br.y - tr.y)) / 2
    val aspect get() = width / max(1.0, height)
    val bounds get() = Box(pts.minOf { it.x }.toInt(), pts.minOf { it.y }.toInt(), pts.maxOf { it.x }.toInt(), pts.maxOf { it.y }.toInt())
    val center get() = Pt(pts.sumOf { it.x } / 4, pts.sumOf { it.y } / 4)

    fun scaled(s: Double) = Quad(Pt(tl.x * s, tl.y * s), Pt(tr.x * s, tr.y * s), Pt(br.x * s, br.y * s), Pt(bl.x * s, bl.y * s))
    /** Rotated by 180° (same corners, opposite order). */
    fun flipped() = Quad(br, bl, tl, tr)
    fun grow(f: Double): Quad {
        val c = center
        fun g(p: Pt) = Pt(c.x + (p.x - c.x) * (1 + f), c.y + (p.y - c.y) * (1 + f))
        return Quad(g(tl), g(tr), g(br), g(bl))
    }
    fun clip(w: Int, h: Int): Quad {
        fun c(p: Pt) = Pt(p.x.coerceIn(0.0, w - 1.0), p.y.coerceIn(0.0, h - 1.0))
        return Quad(c(tl), c(tr), c(br), c(bl))
    }

    /** Splits a quad holding two cards along its long side (side by side) into two halves. */
    fun halves(): List<Quad> {
        fun mid(a: Pt, b: Pt) = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
        val mt = mid(tl, tr); val mb = mid(bl, br)
        return listOf(Quad(tl, mt, mb, bl), Quad(mt, tr, br, mb))
    }

    companion object {
        fun rect(x0: Double, y0: Double, x1: Double, y1: Double) = Quad(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1))

        /** Orders 4 corners as TL, TR, BR, BL with the long side on top (portrait cards turned landscape). */
        fun ordered(tl: Pt, tr: Pt, br: Pt, bl: Pt): Quad {
            val q = Quad(tl, tr, br, bl)
            return if (q.width >= q.height) q else Quad(bl, tl, tr, br)
        }
    }
}

/** 3×3 projective transform. */
class Homography(private val m: DoubleArray) {
    fun map(x: Double, y: Double): Pt {
        val w = m[6] * x + m[7] * y + m[8]
        return Pt((m[0] * x + m[1] * y + m[2]) / w, (m[3] * x + m[4] * y + m[5]) / w)
    }

    companion object {
        /** Transform taking each `src[i]` to `dst[i]` (4 point pairs). */
        fun of(src: List<Pt>, dst: List<Pt>): Homography {
            val a = Array(8) { DoubleArray(9) }
            for (i in 0 until 4) {
                val (x, y) = src[i]; val (u, v) = dst[i]
                a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
                a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
            }
            // Gaussian elimination with partial pivoting
            for (c in 0 until 8) {
                val p = (c until 8).maxBy { abs(a[it][c]) }
                val t = a[c]; a[c] = a[p]; a[p] = t
                val d = a[c][c]; if (abs(d) < 1e-12) continue
                for (k in c..8) a[c][k] /= d
                for (r in 0 until 8) if (r != c) {
                    val f = a[r][c]; if (f == 0.0) continue
                    for (k in c..8) a[r][k] -= f * a[c][k]
                }
            }
            return Homography(DoubleArray(9) { if (it < 8) a[it][8] else 1.0 })
        }
    }
}

/** Pixel operations on ARGB int arrays (shared by the app and the JVM unit tests). */
object CardWarp {
    /** Perspective-corrects [q] of an ARGB page into an [outW]×[outH] ARGB card (bilinear). */
    fun warp(src: IntArray, sw: Int, sh: Int, q: Quad, outW: Int = CardTemplate.W, outH: Int = CardTemplate.H): IntArray {
        val h = Homography.of(listOf(Pt(0.0, 0.0), Pt(outW - 1.0, 0.0), Pt(outW - 1.0, outH - 1.0), Pt(0.0, outH - 1.0)), q.pts)
        val out = IntArray(outW * outH)
        for (y in 0 until outH) for (x in 0 until outW) {
            val p = h.map(x.toDouble(), y.toDouble())
            out[y * outW + x] = sample(src, sw, sh, p.x, p.y)
        }
        return out
    }

    private fun sample(src: IntArray, w: Int, h: Int, fx: Double, fy: Double): Int {
        if (fx < 0 || fy < 0 || fx > w - 1 || fy > h - 1) return -1   // white
        val x0 = fx.toInt(); val y0 = fy.toInt(); val x1 = min(x0 + 1, w - 1); val y1 = min(y0 + 1, h - 1)
        val tx = fx - x0; val ty = fy - y0
        val c00 = src[y0 * w + x0]; val c10 = src[y0 * w + x1]; val c01 = src[y1 * w + x0]; val c11 = src[y1 * w + x1]
        var out = 0xFF shl 24
        for (sh in intArrayOf(16, 8, 0)) {
            val v = ((c00 shr sh and 255) * (1 - tx) + (c10 shr sh and 255) * tx) * (1 - ty) +
                ((c01 shr sh and 255) * (1 - tx) + (c11 shr sh and 255) * tx) * ty
            out = out or (v.toInt().coerceIn(0, 255) shl sh)
        }
        return out
    }

    fun rotate180(px: IntArray): IntArray = px.reversedArray()
}

/**
 * Finds cards on a page by colour: the cards are tinted / darker than the white paper.
 * Threshold on saturation + brightness → morphological close → connected components →
 * 4 extreme corners → keep shapes with card aspect 1.45–1.75; two cards side by side
 * (aspect ≈ 3.2) or stacked (≈ 1.26) are split in half.
 */
object CardDetector {
    fun detect(px: IntArray, w: Int, h: Int): List<Quad> {
        val s = max(1, max(w, h) / 700)
        val sw = w / s; val sh = h / s
        if (sw < 20 || sh < 20) return emptyList()
        var mask = BooleanArray(sw * sh)
        for (y in 0 until sh) for (x in 0 until sw) {
            // average the s×s block
            var r = 0; var g = 0; var b = 0; var n = 0
            var yy = y * s; while (yy < min(h, y * s + s)) { var xx = x * s; while (xx < min(w, x * s + s)) {
                val c = px[yy * w + xx]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255; n++; xx += max(1, s / 2) }; yy += max(1, s / 2) }
            r /= n; g /= n; b /= n
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0.0 else (mx - mn).toDouble() / mx
            mask[y * sw + x] = sat > 0.10 || mx < 200
        }
        val rad = max(2, sw / 250)
        mask = erode(dilate(mask, sw, sh, rad), sw, sh, rad)       // close
        mask = dilate(erode(mask, sw, sh, 1), sw, sh, 1)           // drop specks

        val seen = BooleanArray(sw * sh)
        val out = ArrayList<Quad>()
        val minArea = sw * sh * 0.006
        val stack = IntArray(sw * sh)
        for (start in 0 until sw * sh) {
            if (!mask[start] || seen[start]) continue
            var sp = 0; stack[sp++] = start; seen[start] = true
            var area = 0
            var tl = start; var br = start; var tr = start; var bl = start
            var tlv = Int.MAX_VALUE; var brv = Int.MIN_VALUE; var trv = Int.MIN_VALUE; var blv = Int.MAX_VALUE
            while (sp > 0) {
                val i = stack[--sp]; area++
                val x = i % sw; val y = i / sw
                if (x + y < tlv) { tlv = x + y; tl = i }; if (x + y > brv) { brv = x + y; br = i }
                if (x - y > trv) { trv = x - y; tr = i }; if (x - y < blv) { blv = x - y; bl = i }
                if (x > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[sp++] = i - 1 }
                if (x < sw - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[sp++] = i + 1 }
                if (y > 0 && mask[i - sw] && !seen[i - sw]) { seen[i - sw] = true; stack[sp++] = i - sw }
                if (y < sh - 1 && mask[i + sw] && !seen[i + sw]) { seen[i + sw] = true; stack[sp++] = i + sw }
            }
            if (area < minArea) continue
            fun p(i: Int) = Pt((i % sw + 0.5) * s, (i / sw + 0.5) * s)
            val q = Quad.ordered(p(tl), p(tr), p(br), p(bl))
            val quadArea = polyArea(q) / (s.toDouble() * s)
            if (quadArea <= 0 || area / quadArea < 0.80) continue          // not a filled 4-cornered shape
            if (q.width > w * 0.98 && q.height > h * 0.98) continue        // the whole page
            when (q.aspect) {
                in 1.45..1.75 -> out += q
                in 2.9..3.5 -> out += q.halves()
                in 1.15..1.38 -> out += q.halves().map { Quad.ordered(it.tl, it.tr, it.br, it.bl) }   // two cards stacked
            }
        }
        return out.sortedWith(compareBy<Quad> { (it.center.y / max(1.0, it.height * 0.6)).toInt() }.thenBy { it.center.x })
    }

    private fun polyArea(q: Quad): Double {
        val p = q.pts; var a = 0.0
        for (i in 0 until 4) { val j = (i + 1) % 4; a += p[i].x * p[j].y - p[j].x * p[i].y }
        return abs(a) / 2
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int, r: Int) = morph(m, w, h, r, true)
    private fun erode(m: BooleanArray, w: Int, h: Int, r: Int) = morph(m, w, h, r, false)

    /** Separable square max/min filter using running counts. */
    private fun morph(m: BooleanArray, w: Int, h: Int, r: Int, dil: Boolean): BooleanArray {
        val t = BooleanArray(w * h); val o = BooleanArray(w * h)
        for (y in 0 until h) { var cnt = 0
            for (x in -r until w + r) {
                val a = x + r; if (a < w && m[y * w + a] == dil) cnt++
                val b = x - r - 1; if (b in 0 until w && m[y * w + b] == dil) cnt--
                if (x in 0 until w) t[y * w + x] = if (dil) cnt > 0 else cnt == 0
            } }
        for (x in 0 until w) { var cnt = 0
            for (y in -r until h + r) {
                val a = y + r; if (a < h && t[a * w + x] == dil) cnt++
                val b = y - r - 1; if (b in 0 until h && t[b * w + x] == dil) cnt--
                if (y in 0 until h) o[y * w + x] = if (dil) cnt > 0 else cnt == 0
            } }
        return o
    }
}
