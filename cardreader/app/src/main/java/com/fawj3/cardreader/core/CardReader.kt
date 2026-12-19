package com.fawj3.cardreader.core

/**
 * Reads one perspective-corrected card (1600×1009) from its OCR lines using the template
 * regions of `card_regions.json`. The template is first moved onto the real card with an
 * anchor (MRZ block on the back, the 12-digit number on the front).
 */
object CardReader {
    sealed class Side {
        /** [regions] are the refined template regions (normalized) for cropping. */
        data class Back(val read: BackRead, val regions: Map<String, Region>) : Side()
        data class Front(val read: FrontRead, val regions: Map<String, Region>) : Side()
        /** The 12-digit number was found, but not where the template puts it: the card is upside down. */
        data object UpsideDown : Side()
        data object Nothing : Side()
    }

    private val DOC_RX = Regex("(?<![A-Z0-9])([A-Z][A-Z0-9][0-9]{7})(?![0-9])")

    /** Doc number like AL7279172 / A71664828 / G70215827 from a text line. */
    fun docNo(text: String): String? {
        val t = text.uppercase().replace(Regex("[\\s.\\-]"), "")
        // digits part: O→0, I→1 … after the first two characters
        for (m in Regex("[A-Z][A-Z0-9][0-9OIlSBZG]{7}").findAll(t)) {
            val v = m.value
            val fixed = v.take(2) + MrzParser.fixDigits(v.drop(2))
            if (DOC_RX.matches(fixed)) return fixed
        }
        return null
    }

    private fun norm(b: Box, w: Int, h: Int) = Region(b.x0.toDouble() / w, b.y0.toDouble() / h, b.x1.toDouble() / w, b.y1.toDouble() / h)

    fun read(lines: List<OcrLine>, w: Int = CardTemplate.W, h: Int = CardTemplate.H): Side {
        val pa = PageAnalyzer.analyze(lines, w, h)
        val back = pa.backs.firstOrNull { it.mrz.nid != null || it.mrz.birth != null }
        if (back != null) return readBack(back, lines, w, h)
        val front = pa.fronts.maxByOrNull { it.nidBox.w }
        if (front != null) {
            val c = norm(front.nidBox, w, h)
            val r = CardTemplate.FRONT.getValue("nid_front")
            // the number belongs in the upper middle of the card; elsewhere → rotated 180°
            if (c.cy > 0.5 || c.cx < 0.3) return Side.UpsideDown
            val regions = CardTemplate.refine(CardTemplate.FRONT, CardTemplate.NID_TEXT, c)
            if (!regions.getValue("nid_front").let { Region(it.x0 - 0.1, it.y0 - 0.1, it.x1 + 0.1, it.y1 + 0.1) }.contains(c.cx, c.cy) &&
                !r.contains(c.cx, c.cy)) return Side.UpsideDown
            val docBox = regions.getValue("doc_no_front")
            val doc = lines.filter { l -> norm(l.box, w, h).let { docBox.copy(y0 = docBox.y0 - 0.05, x1 = docBox.x1 + 0.1).contains(it.cx, it.cy) } }
                .firstNotNullOfOrNull { docNo(it.text) }
                ?: lines.filter { norm(it.box, w, h).cy > 0.75 }.firstNotNullOfOrNull { docNo(it.text) }
            val nameR = regions.getValue("name"); val mfR = regions.getValue("mother_father")
            val nameBox = Region(nameR.x0, nameR.y0, nameR.x1, mfR.y1).toBox(w, h, 0.02)
            return Side.Front(front.copy(nameBox = nameBox, cardBox = Box(0, 0, w, h), docNo = doc, via = "card"), regions)
        }
        // MRZ seen upside down is reported by the caller trying 180°
        return Side.Nothing
    }

    private fun readBack(b: BackRead, lines: List<OcrLine>, w: Int, h: Int): Side {
        val mrzFound = norm(b.mrzBox, w, h)
        val regions = CardTemplate.refine(CardTemplate.BACK, CardTemplate.MRZ_BLOCK, mrzFound)
        fun inR(name: String, l: OcrLine): Boolean {
            val r = regions.getValue(name); val c = norm(l.box, w, h)
            // dates are printed in the middle column; allow the line to stick out sideways
            return c.cy in (r.y0 - r.h * 0.12)..(r.y1 + r.h * 0.12) && c.x1 > r.x0 && c.x0 < r.x1 + 0.1
        }
        fun dateIn(name: String) = lines.filter { inR(name, it) }.firstNotNullOfOrNull { CardText.dates(it.text).firstOrNull() }
        val issue = dateIn("issue_date"); val exp = dateIn("expiry_date"); val birth = dateIn("birth_date")
        val fam = lines.filter { inR("family_no", it) }.firstNotNullOfOrNull { CardText.familyNumber(it.text) } ?: b.fam
        return Side.Back(b.copy(issueTxt = issue, expiryTxt = exp, birthTxt = birth, fam = fam, cardBox = Box(0, 0, w, h), via = "card"), regions)
    }

    /** All issue-date candidates of a back: the region reading, its 2× re-read, then the other dates read above the MRZ. */
    fun issueCandidates(b: BackRead): List<String> =
        (listOfNotNull(b.issueTxt) + b.issueAlts + b.dates.filter { it != b.expiryTxt && it != b.birthTxt && it != b.mrz.expiry && it != b.mrz.birth }).distinct()
}
