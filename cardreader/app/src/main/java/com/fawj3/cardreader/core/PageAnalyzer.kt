package com.fawj3.cardreader.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds card backs (anchored on MRZ line 1 `IDIRQ…`) and card fronts (anchored on the big
 * 12-digit number) in the OCR lines of one page. Works without card edges, so it copes with
 * flatbed scans, photos and any number of cards per page. All distances are relative to the
 * size of the anchor, so it works for a full A4 page and for a single-card photo alike.
 */
object PageAnalyzer {
    private val NID_RX = Regex("(?<!\\d)[12]\\d{11}(?!\\d)")

    private fun up(s: String) = s.uppercase().replace('«', '<').replace(Regex("[^A-Z0-9<]"), "")

    fun isMrz1(t: String): Boolean {
        val u = up(t)
        return u.length >= 20 && (Regex("^[I1][D0O][I1]R[Q0O]").containsMatchIn(u) || Regex("IDIRQ|IDIR0|I0IRQ").containsMatchIn(u.take(9)))
    }

    private fun isMrz2(t: String): Boolean {
        val u = up(t)
        if (u.length < 15) return false
        val c = MrzParser.fixDigits(u.take(7)) + u[7] + MrzParser.fixDigits(u.substring(8, 15))
        return Regex("^\\d{7}[MF<]\\d{7}").containsMatchIn(c) || u.contains("IRQ") && Regex("\\d{6}").containsMatchIn(u)
    }

    fun analyze(lines0: List<OcrLine>, pageW: Int, pageH: Int, page: Int = 0): PageResult {
        val lines = lines0.sortedBy { it.box.y0 }
        val used = HashSet<Int>()
        val backs = ArrayList<BackRead>()

        lines.forEachIndexed { i, l ->
            if (!isMrz1(l.text) || i in used) return@forEachIndexed
            val mw = maxOf(l.box.w, 1)
            val near = { q: OcrLine, j: Int -> j != i && j !in used && abs(q.box.x0 - l.box.x0) < 0.16 * mw }
            var j2 = -1; var j3 = -1
            lines.forEachIndexed { j, q ->
                if (j2 < 0 && near(q, j) && q.box.y0 > l.box.y0 + 0.01 * mw && q.box.y0 < l.box.y0 + 0.2 * mw && isMrz2(q.text)) j2 = j
            }
            val minY3 = if (j2 >= 0) lines[j2].box.y0.toDouble() else l.box.y0 + 0.05 * mw
            lines.forEachIndexed { j, q ->
                if (j3 < 0 && j != j2 && near(q, j) && q.box.y0 > minY3 &&
                    q.box.y0 < l.box.y0 + 0.36 * mw && (q.text.contains('<') || Regex("^[A-Z<KLC]{10,}$").matches(up(q.text)))) j3 = j
            }
            used += i; if (j2 >= 0) used += j2; if (j3 >= 0) used += j3
            val txt = listOf(l.text, if (j2 >= 0) lines[j2].text else "", if (j3 >= 0) lines[j3].text else "").joinToString("\n")
            val mrz = MrzParser.parse(txt) ?: Mrz()
            val mrzLines = listOfNotNull(l, lines.getOrNull(j2), lines.getOrNull(j3))
            val mrzBox = Box(mrzLines.minOf { it.box.x0 }, mrzLines.minOf { it.box.y0 }, mrzLines.maxOf { it.box.x1 }, mrzLines.maxOf { it.box.y1 })

            // header text above the MRZ in the same card: dates and the family number
            val dts = ArrayList<Pair<String, Int>>()
            var fam: String? = null
            lines.forEachIndexed { j, q ->
                if (j in used) return@forEachIndexed
                val inX = q.box.x1 > l.box.x0 - 0.08 * mw && q.box.x0 < l.box.x1 + 0.08 * mw
                if (inX && q.box.y0 < l.box.y0 && q.box.y0 > l.box.y0 - 0.68 * mw) {
                    CardText.dates(q.text).forEach { dts += it to q.box.y0 }
                    if (fam == null) fam = CardText.familyNumber(q.text)
                }
            }
            dts.sortBy { it.second }
            val cardH = (mw / 0.92 / 1.585).roundToInt()
            val cardBox = Box(l.box.x0 - (0.04 * mw).toInt(), mrzBox.y1 - cardH, l.box.x1 + (0.04 * mw).toInt(), mrzBox.y1 + (0.06 * mw).toInt())
                .pad(0, 0, pageW, pageH).let { Box(maxOf(0, it.x0), maxOf(0, it.y0), minOf(pageW, it.x1), minOf(pageH, it.y1)) }
            backs += BackRead(mrz, dts.map { it.first }.distinct(), fam, mrzBox, cardBox, txt)
        }

        // fronts: a line that is (almost) only a 12-digit number, not part of an MRZ
        val fronts = ArrayList<FrontRead>()
        lines.forEachIndexed { j, q0 ->
            if (j in used || q0.text.contains('<') || isMrz1(q0.text)) return@forEachIndexed
            // the number can be glued to OCR noise: take the 12-digit token and its share of the line box
            val txt = CardText.asciiDigits(q0.text)
            val tok = Regex("[0-9OoIlSBZ]{12,14}").findAll(txt.replace(Regex("(?<=\\d) (?=\\d)"), ""))
                .map { MrzParser.fixDigits(it.value.uppercase()) }.firstNotNullOfOrNull { NID_RX.find(it)?.value } ?: return@forEachIndexed
            val start = txt.indexOf(tok.take(4)).coerceAtLeast(0)
            val q = if (txt.length > 15 && txt.isNotEmpty()) {
                val cw = q0.box.w.toDouble() / txt.length
                OcrLine(tok, Box((q0.box.x0 + start * cw).toInt(), q0.box.y0, (q0.box.x0 + (start + 12) * cw).toInt().coerceAtMost(q0.box.x1), q0.box.y1))
            } else q0
            val m = NID_RX.find(tok) ?: return@forEachIndexed
            if (backs.any { it.mrzBox.x0 - 5 <= q.box.cx && q.box.cx <= it.mrzBox.x1 + 5 && q.box.cy in it.cardBox.y0..it.mrzBox.y1 }) return@forEachIndexed
            if (q.box.w < pageW * 0.04 || q.box.h > q.box.w) return@forEachIndexed
            if (fronts.any { it.nid == m.value && abs(it.nidBox.cy - q.box.cy) < q.box.w }) return@forEachIndexed
            val nw = q.box.w
            // name lines are below the number, right-aligned (the photo is on the left)
            val nameBox = Box((q.box.x0 - 0.10 * nw).toInt(), (q.box.y1 + 0.02 * nw).toInt(),
                (q.box.x1 + 1.30 * nw).toInt(), (q.box.y1 + 0.80 * nw).toInt()).clip(pageW, pageH)
            val cardW = nw * 2.9
            val cardBox = Box((q.box.cx - cardW / 2).toInt(), (q.box.y0 - 0.25 * nw).toInt(),
                (q.box.cx + cardW / 2).toInt(), (q.box.y0 - 0.25 * nw + cardW / 1.585).toInt()).clip(pageW, pageH)
            fronts += FrontRead(m.value, q.box, nameBox, cardBox)
        }
        return PageResult(page, backs, fronts, lines.size, lines.joinToString("\n") { it.text })
    }

    private fun Box.clip(w: Int, h: Int) = Box(x0.coerceIn(0, w), y0.coerceIn(0, h), x1.coerceIn(0, w), y1.coerceIn(0, h))
}
