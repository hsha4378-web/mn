package com.fawj3.cardreader.ocr

import android.content.Context
import android.graphics.Bitmap
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.Files

/**
 * One page, read card by card (spec v2 §1):
 *  1. find every card by colour → perspective-correct to 1600×1009 → flat-field normalise →
 *     ML Kit → which side? (MRZ = back, 12-digit number = front; else try 180°) → read each
 *     field from its template region (refined with the MRZ / number anchor, 12 % padding);
 *     names: one Tesseract line per name-value crop (never the photo).
 *  2. whole-page ML Kit for anything the colour step missed (white cards, touching cards):
 *     each MRZ / number found there gives the card rectangle, which is warped and read the same way;
 *     if even that fails, the old anchor reading is kept so nothing is lost.
 *  3. nothing at all → the page is retried rotated 90/270/180.
 */
class PageProcessor(private val ctx: Context) : AutoCloseable {
    private val latin = LatinOcr()
    private var arabicOcr: ArabicOcr? = null
    private val arabic: ArabicOcr get() = arabicOcr ?: ArabicOcr(ctx).also { arabicOcr = it }

    private class Card(val q: Quad, val side: CardReader.Side)

    /** Where the name crops of one card are saved (job pages or a guided slot). */
    class CropFiles(val field: (nid: String, field: String) -> java.io.File, val stack: (nid: String) -> java.io.File)
    private fun jobFiles(jobId: Long, page: Int) = CropFiles({ n, f -> Files.fieldCrop(ctx, jobId, page, n, f) }, { n -> Files.nameCrop(ctx, jobId, page, n) })

    /**
     * v4 guided capture: one card side in a photo. The largest colour-detected card is used, else
     * the on-screen guide frame (centred, 90 % wide, ISO aspect). Tries the photo rotated 90/270/180
     * as well. The colour card, warped to 1600×1009, is saved to [cardOut] (JPEG 85).
     */
    suspend fun readSingle(photo: Bitmap, files: CropFiles, cardOut: java.io.File): CardReader.Side? {
        for (deg in listOf(0, 90, 270, 180)) {
            val b = if (deg == 0) photo else Imaging.rotate(photo, deg)
            try {
                val w = b.width; val h = b.height
                val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
                val quads = CardDetector.detect(px, w, h).sortedByDescending { it.bounds.w.toLong() * it.bounds.h }.take(2)
                val cw = w * 0.9; val ch = cw / 1.586
                val guide = Quad(Pt((w - cw) / 2, (h - ch) / 2), Pt((w + cw) / 2, (h - ch) / 2), Pt((w + cw) / 2, (h + ch) / 2), Pt((w - cw) / 2, (h + ch) / 2))
                for (q in quads + guide) {
                    val side = readQuad(files, px, w, h, q) { Imaging.saveJpeg(it, cardOut, 85) }
                    if (side is CardReader.Side.Back || side is CardReader.Side.Front) return side
                }
            } finally { if (b !== photo) b.recycle() }
        }
        return null
    }

    suspend fun process(jobId: Long, page: Int, source: () -> Bitmap): PageResult {
        val bmp = source()
        try {
            Imaging.saveJpeg(bmp, Files.pageImage(ctx, jobId, page))
            val first = processOriented(jobId, page, bmp)
            if (first.backs.isNotEmpty() || first.fronts.isNotEmpty()) return first
            for (deg in listOf(90, 270, 180)) {
                val r = Imaging.rotate(bmp, deg)
                try {
                    val res = processOriented(jobId, page, r)
                    if (res.backs.isNotEmpty() || res.fronts.isNotEmpty()) {
                        Imaging.saveJpeg(r, Files.pageImage(ctx, jobId, page))   // boxes refer to the rotated page
                        return res.copy(rotation = deg)
                    }
                } finally { if (r !== bmp) r.recycle() }
            }
            return first
        } finally {
            bmp.recycle()
        }
    }

    private suspend fun processOriented(jobId: Long, page: Int, colour: Bitmap): PageResult {
        val w = colour.width; val h = colour.height
        val px = IntArray(w * h)
        colour.getPixels(px, 0, w, 0, 0, w, h)

        // 1. cards found by colour
        val quads = CardDetector.detect(px, w, h)
        val cards = ArrayList<Card>()
        for (q in quads) readQuad(jobFiles(jobId, page), px, w, h, q)?.let { cards += Card(q, it) }

        // 2. whole page (anchors) for what the colour step missed
        val gray = colour.copy(Bitmap.Config.ARGB_8888, true)
        val pageRes = try {
            Imaging.normalize(gray)
            PageAnalyzer.analyze(latin.lines(gray), w, h, page)
        } finally { gray.recycle() }
        fun covered(b: Box) = cards.any { c -> c.q.bounds.let { b.cx in it.x0..it.x1 && b.cy in it.y0..it.y1 } }
        val backs = ArrayList<BackRead>(); val fronts = ArrayList<FrontRead>()
        for (c in cards) when (val s = c.side) {
            is CardReader.Side.Back -> backs += s.read
            is CardReader.Side.Front -> fronts += s.read
            else -> {}
        }
        for (b in pageRes.backs) {
            if (covered(b.mrzBox)) continue
            val q = CardTemplate.cardFromMrz(b.mrzBox).clip(w, h)
            val s = readQuad(jobFiles(jobId, page), px, w, h, q)
            if (s is CardReader.Side.Back && s.read.mrz.nid != null) { backs += s.read; cards += Card(q, s) } else backs += b
        }
        for (f in pageRes.fronts) {
            if (covered(f.nidBox)) continue
            val q = CardTemplate.cardFromNid(f.nidBox).clip(w, h)
            val s = readQuad(jobFiles(jobId, page), px, w, h, q)
            if (s is CardReader.Side.Front) { fronts += s.read; cards += Card(q, s) }
            else fronts += readFrontOld(jobId, page, colour, f)
        }
        return PageResult(page, backs, fronts, pageRes.lineCount, pageRes.rawText, 0, quads.size)
    }

    /** Warps one card and reads it; tries 180° when the first reading finds nothing / an upside-down front. */
    private suspend fun readQuad(files: CropFiles, px: IntArray, w: Int, h: Int, q0: Quad, keep: ((Bitmap) -> Unit)? = null): CardReader.Side? {
        for (q in listOf(q0, q0.flipped())) {
            val card = Imaging.fromPixels(CardWarp.warp(px, w, h, q), CardTemplate.W, CardTemplate.H)
            val colour = keep?.let { card.copy(Bitmap.Config.ARGB_8888, false) }
            try {
                Imaging.normalize(card, 0.03)
                val side = CardReader.read(latin.lines(card))
                val toPage = Homography.of(listOf(Pt(0.0, 0.0), Pt(CardTemplate.W.toDouble(), 0.0), Pt(CardTemplate.W.toDouble(), CardTemplate.H.toDouble()), Pt(0.0, CardTemplate.H.toDouble())), q.pts)
                fun pageBox(b: Box): Box {
                    val p = listOf(toPage.map(b.x0.toDouble(), b.y0.toDouble()), toPage.map(b.x1.toDouble(), b.y0.toDouble()),
                        toPage.map(b.x1.toDouble(), b.y1.toDouble()), toPage.map(b.x0.toDouble(), b.y1.toDouble()))
                    return Box(p.minOf { it.x }.toInt(), p.minOf { it.y }.toInt(), p.maxOf { it.x }.toInt(), p.maxOf { it.y }.toInt())
                }
                when (side) {
                    is CardReader.Side.Back -> {
                        var b = side.read
                        // issue date that breaks the 6y/10y/age-12 rule → re-read its crop at 2×
                        val exp = b.mrz.expiry
                        if (exp != null && (b.issueTxt == null || Assembler.issueFor(listOf(b.issueTxt!!), exp, b.mrz.birth).flag != Assembler.F_OK)) {
                            val r = side.regions.getValue("issue_date").toBox(card.width, card.height)
                            val c = Imaging.crop(card, r); val c2 = Imaging.scale(c, 2f); c.recycle()
                            val alts = latin.lines(c2).flatMap { CardText.dates(it.text) }
                            c2.recycle()
                            b = b.copy(issueAlts = alts)
                        }
                        colour?.let(keep)
                        return CardReader.Side.Back(b.copy(cardBox = q.bounds, mrzBox = pageBox(b.mrzBox)), side.regions)
                    }
                    is CardReader.Side.Front -> {
                        val f = side.read
                        val names = readNames(files, card, f.nid, side.regions)
                        colour?.let(keep)
                        return CardReader.Side.Front(f.copy(cardBox = q.bounds, nidBox = pageBox(f.nidBox), nameBox = pageBox(f.nameBox), names = names,
                            rawText = names.let { listOf(it.name, it.father, it.grand, it.mother, it.motherFather).joinToString("\n") }), side.regions)
                    }
                    else -> {}
                }
            } finally { card.recycle(); colour?.recycle() }
        }
        return null
    }

    /** One Tesseract line per name-value region; crops saved for review and Gemini. The photo region is never touched. */
    private fun readNames(files: CropFiles, card: Bitmap, nid: String, regions: Map<String, Region>): FrontNames {
        val parts = ArrayList<Pair<String, Bitmap>>()
        val text = HashMap<String, String>()
        for ((field, tag) in CardTemplate.NAME_FIELDS) {
            val box = regions.getValue(field).toBox(card.width, card.height, pad = 0.12, padRight = 0.02)
            val crop = Imaging.fieldCrop(card, box)
            Imaging.saveJpeg(crop, files.field(nid, field), 90)
            text[field] = try { CardText.normalizeName(arabic.readLine(crop)) } catch (_: Throwable) { "" }
            parts += tag to crop
        }
        val sexCrop = Imaging.fieldCrop(card, regions.getValue("sex").toBox(card.width, card.height, pad = 0.12, padRight = 0.02))
        val sexTxt = try { arabic.readLine(sexCrop) } catch (_: Throwable) { "" }
        sexCrop.recycle()
        val stacked = Imaging.stackLabelled(parts)   // recycles the parts
        Imaging.saveJpeg(stacked, files.stack(nid), 88)
        stacked.recycle()
        val sex = when {
            Regex("ذكر|ذکر|نێر").containsMatchIn(sexTxt) -> "M"
            Regex("انث|أنث|مێ").containsMatchIn(sexTxt) -> "F"
            else -> null
        }
        return FrontNames(text["name"].orEmpty(), text["father"].orEmpty(), text["grandfather"].orEmpty(),
            text["mother"].orEmpty(), text["mother_father"].orEmpty(), sex, "tesseract")
    }

    /** v1 reading of a front found only by its number on the page (no usable card rectangle). */
    private fun readFrontOld(jobId: Long, page: Int, bmp: Bitmap, f: FrontRead): FrontRead {
        val crop = Imaging.crop(bmp, f.nameBox, maxW = 1100, minScale = 1f, maxScale = 3f)
        Imaging.normalize(crop)
        Imaging.saveJpeg(crop, Files.nameCrop(ctx, jobId, page, f.nid), 90)
        val text = try { arabic.read(crop) } catch (_: Throwable) { "" }
        crop.recycle()
        return f.copy(names = CardText.parseFront(text, "tesseract"), rawText = text)
    }

    override fun close() { latin.close(); arabicOcr?.close() }
}
