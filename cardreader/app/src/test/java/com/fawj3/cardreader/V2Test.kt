package com.fawj3.cardreader

import com.fawj3.cardreader.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Acceptance tests of UPDATE_PROMPT_v2 §7. */
class V2Test {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val dict by lazy { NameDictionary(NameDictionary.fromJson(res("kurdish_names_fawj3.json"))) }

    // ---------------------------------------------------------------- §5.2 MRZ transliteration
    @Test fun mrzExamplesAllMatch() {
        val ex = listOf("محمد" to "MXHMD", "مریوان" to "MRYWAN", "دیدار" to "DXYADAR", "میرڤان" to "MXYARVAN",
            "کاروان" to "KARWAN", "بازین" to "BARXYAN", "بارین" to "BARXYAN", "شادۆست" to "XSHADXOVST",
            "کیوان" to "KHXYAWAN", "نمە" to "NMH")
        for ((ar, mrz) in ex) assertTrue("$ar ↔ $mrz", Translit.mrzAgrees(ar, mrz))
        // and clearly different names do not match
        assertFalse(Translit.mrzAgrees("کاروان", "MXHMD"))
        assertFalse(Translit.mrzAgrees("دیدار", "KARWAN"))
    }

    @Test fun regionsEqualCardRegionsJson() {
        val o = org.json.JSONObject(res("card_regions.json"))
        for ((side, map) in listOf("front" to CardTemplate.FRONT, "back" to CardTemplate.BACK)) {
            val js = o.getJSONObject(side)
            for (k in js.keys()) {
                val a = js.getJSONArray(k); val r = map[k] ?: error("missing $side.$k")
                assertEquals(listOf(a.getDouble(0), a.getDouble(1), a.getDouble(2), a.getDouble(3)), listOf(r.x0, r.y0, r.x1, r.y1))
            }
        }
    }

    // ---------------------------------------------------------------- §1 region mapping on a warped card
    @Test fun detectWarpAndMapRegions() {
        val w = 1400; val h = 1000
        val page = IntArray(w * h) { -1 }                     // white paper
        // a light-blue card, rotated 8°, 640×404, with a dark marker inside its "name" region
        val cx = 700.0; val cy = 480.0; val cw = 640.0; val ch = cw / 1.585; val a = Math.toRadians(8.0)
        val marker = CardTemplate.FRONT.getValue("name")
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            val u = (dx * cos(a) + dy * sin(a)) / cw + 0.5; val v = (-dx * sin(a) + dy * cos(a)) / ch + 0.5
            if (u in 0.0..1.0 && v in 0.0..1.0)
                page[y * w + x] = if (marker.contains(u, v)) 0xFF202020.toInt() else 0xFFB4D2F0.toInt()
        }
        val quads = CardDetector.detect(page, w, h)
        assertEquals(1, quads.size)
        assertEquals(1.585, quads[0].aspect, 0.08)
        val card = CardWarp.warp(page, w, h, quads[0], 400, 252)
        // the marker must be dark at the centre of the template's name region, light elsewhere
        fun at(r: Region) = card[(r.cy * 252).toInt() * 400 + (r.cx * 400).toInt()] and 0xFF
        assertTrue(at(marker) < 80)
        assertTrue(at(CardTemplate.FRONT.getValue("mother")) > 150)
        assertTrue(at(CardTemplate.FRONT.getValue("nid_front")) > 150)
    }

    @Test fun splitsTwoCardsSideBySide() {
        val w = 1500; val h = 700
        val page = IntArray(w * h) { -1 }
        for (y in 200 until 500) for (x in 50 until 1001) page[y * w + x] = 0xFFB4D2F0.toInt()   // 951×300 ≈ 3.17
        val q = CardDetector.detect(page, w, h)
        assertEquals(2, q.size)
        assertTrue(q[0].center.x < q[1].center.x)
    }

    @Test fun anchorRefineMovesRegions() {
        val found = CardTemplate.MRZ_BLOCK.let { Region(it.x0, it.y0 + 0.03, it.x1, it.y1 + 0.03) }
        val r = CardTemplate.refine(CardTemplate.BACK, CardTemplate.MRZ_BLOCK, found)
        assertEquals(CardTemplate.BACK.getValue("issue_date").y0 + 0.03, r.getValue("issue_date").y0, 1e-6)
    }

    @Test fun readsBackRegionsAndFrontDocNumber() {
        val lines = listOf(
            OcrLine("2020/02/03", Box(560, 125, 980, 170)),         // issue_date row
            OcrLine("2026/02/02", Box(560, 195, 980, 240)),         // expiry_date row
            OcrLine("2010/01/01", Box(560, 340, 980, 385)),         // birth_date row
            OcrLine("1317E3671504835014", Box(500, 410, 1000, 460)),
            OcrLine("IDIRQAL72791724201001010003<<<", Box(80, 640, 1520, 720)),
            OcrLine("1001015M2602028IRQ<<<<<<<<<<<4", Box(80, 750, 1520, 830)),
            OcrLine("<<ADXAM<<<<<<<<<<<<<<<<<<<<<<<", Box(80, 860, 1520, 940)),
        )
        val side = CardReader.read(lines)
        assertTrue(side is CardReader.Side.Back)
        val b = (side as CardReader.Side.Back).read
        assertEquals("2020-02-03", b.issueTxt); assertEquals("2026-02-02", b.expiryTxt); assertEquals("2010-01-01", b.birthTxt)
        assertEquals("1317E3671504835014", b.fam)
        assertEquals("AL7279172", b.mrz.docNo)

        val f = CardReader.read(listOf(OcrLine("201001010003", Box(700, 250, 1300, 320)), OcrLine("AL7279172", Box(80, 900, 520, 960))))
        assertTrue(f is CardReader.Side.Front)
        assertEquals("AL7279172", (f as CardReader.Side.Front).read.docNo)
        // the same front upside down: the number sits low and left
        assertEquals(CardReader.Side.UpsideDown, CardReader.read(listOf(OcrLine("201001010003", Box(300, 690, 900, 760)))))
        assertEquals("A71664828", CardReader.docNo("A7I664828"))
    }

    // ---------------------------------------------------------------- §2 pairing
    private val fam = "1315L0M73740011901"
    private fun back(nid: String, birth: String, sex: String, exp: String, doc: String = "", name: String = "", box: Box = Box(0, 0, 10, 10), issue: String? = null) =
        BackRead(Mrz(nid, doc, birth, sex, exp, name, true, true, true), emptyList(), fam, box, box, "", issueTxt = issue)
    private fun front(nid: String, name: String, father: String, grand: String, mother: String = "", doc: String? = null, box: Box = Box(0, 0, 10, 10)) =
        FrontRead(nid, box, box, box, FrontNames(name, father, grand, mother, "", null, "gemini"), docNo = doc)

    @Test fun pairsByDocNumberEvenWhenNidIsMisread() {
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", "AL7279172", "AKAR"),
        ), listOf(front("123456789012", "ئاکار", "جبار", "حسن", doc = "AL7279172")), 2))
        val f = Assembler().build(pages).single()
        val p = f.members.single()
        assertTrue(p.hasFront && p.hasBack)
        assertEquals("ئاکار", p.name)
        assertTrue(p.flags.any { it.code == "nid_diff" && it.severity == Severity.ERROR })
    }

    @Test fun pairsByPositionInSameRow() {
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", box = Box(1100, 100, 2000, 670)),
            back("201001010003", "2010-01-01", "M", "2026-01-01", box = Box(1100, 800, 2000, 1370)),
        ), listOf(
            front("555555555555", "ئاکار", "جبار", "حسن", box = Box(100, 110, 1000, 680)),
            front("666666666666", "ئادەم", "ئاکار", "جبار", box = Box(100, 790, 1000, 1360)),
        ), 4))
        val f = Assembler().build(pages).single()
        assertEquals(2, f.members.size)
        assertEquals("ئاکار", f.members.first { it.nid == "198001010001" }.name)
        assertEquals("ئادەم", f.members.first { it.nid == "201001010003" }.name)
        assertTrue(f.members.all { m -> m.flags.any { it.code == "pair_pos" } })
    }

    @Test fun backWithoutFrontGetsANameFromFamilyRules() {
        val roster = UpnList.fromRows(listOf(listOf("UPN", "ناو", "ژمارەی کارتی نیشتیمانی"), listOf("U1", "مریوان محمد علی", "198001010001")))
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", name = "MRYWAN"),
            back("201601010003", "2016-01-01", "M", "2022-03-01", name = "DXYADAR"),
        ), listOf(front("198001010001", "مزیوان", "محمد", "علی")), 2))
        val f = Assembler(NameDictionary(NameDictionary.fromJson(res("kurdish_names_fawj3.json"))), roster = roster).build(pages).single()
        val pesh = f.peshmerga!!
        assertEquals("مریوان", pesh.name); assertEquals("محمد", pesh.father); assertEquals("علی", pesh.grand)   // roster wins over OCR
        assertEquals("U1", f.upn)
        val child = f.children.single()
        assertEquals("دیدار", child.name)
        assertEquals("مریوان", child.father); assertEquals("محمد", child.grand)
        assertTrue(child.flags.any { it.code == "no_front" })
        assertEquals("دیدار مریوان محمد", com.fawj3.cardreader.export.Names.child(child, pesh))
    }

    @Test fun rosterSetsChildFatherAndGrandfather() {
        val roster = UpnList.fromRows(listOf(listOf("UPN", "ناو", "ژمارەی کارتی نیشتیمانی"), listOf("U1", "مریوان محمد علی", "198001010001")))
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", name = "MRYWAN"),
            back("201601010003", "2016-01-01", "F", "2022-03-01", name = "NMH"),
        ), listOf(front("198001010001", "مریوان", "محمد", "علی"), front("201601010003", "نمە", "مزیوان", "محمو")), 2))
        val c = Assembler(dict, roster = roster).build(pages).single().children.single()
        assertEquals("مریوان", c.father); assertEquals("محمد", c.grand)
        assertEquals('✔', c.nameStatus["father"]); assertEquals('✔', c.nameStatus["name"])
    }

    @Test fun notInRosterIsFlaggedAndCanBePicked() {
        val roster = UpnList.fromRows(listOf(listOf("UPN", "ناو", "ژمارەی کارتی نیشتیمانی"), listOf("U9", "کاروان احمد محمود", "197001010009")))
        val pages = listOf(PageResult(0, listOf(back("198001010001", "1980-01-01", "M", "2031-01-01", name = "KARWAN")),
            listOf(front("198001010001", "کاروان", "احمد", "محمود")), 1))
        val f = Assembler(roster = roster).build(pages).single()
        assertTrue(f.flags.any { it.code == "not_in_list" || it.code == "list_by_name" })
        val picked = Assembler(roster = roster).build(pages, familyEdits = mapOf(fam to FamilyEdit(fam, rosterNid = "197001010009"))).single()
        assertEquals("U9", picked.upn); assertTrue(picked.infoPicked)
    }

    // ---------------------------------------------------------------- §5 dictionary
    @Test fun dictionaryCorrectsOnlyWhenMrzAgrees() {
        assertEquals('✔', dict.check("محمد", "MXHMD").status)
        val c = dict.check("مزیوان", "MRYWAN")
        assertEquals("مریوان", c.fix)
        // no MRZ → suggestions only, never an automatic change
        val c2 = dict.check("مزیوان", null)
        assertNull(c2.fix); assertTrue("مریوان" in c2.alts)
        assertTrue(dict.candidates("", "KARWAN", n = 30).take(3).contains("کاروان"))
    }

    // ---------------------------------------------------------------- §6 children
    @Test fun childIssueRulesWithDigitSwaps() {
        // 6-year card: expiry 2026-02-02 → issue 2020-02-03; OCR read 2020-02-08 (3↔8)
        assertEquals(Assembler.IssueResult("2020-02-03", Assembler.F_OK), Assembler.issueFor(listOf("2020-02-08"), "2026-02-02", "2010-01-01"))
        // 1↔7 in the year
        assertEquals("2021-05-10", Assembler.issueFor(listOf("2027-05-10"), "2031-05-09", "1985-01-01").issue)
        // unfixable → keep OCR, mark
        assertEquals(Assembler.F_MISMATCH, Assembler.issueFor(listOf("2019-11-21"), "2026-02-02", "2010-01-01").flag)
        // age-12 cap without a reading → needs a scan
        assertEquals(Assembler.IssueResult("", Assembler.F_NEEDS_SCAN), Assembler.issueFor(emptyList(), Dates.age12Cap("2016-04-20"), "2016-04-20"))
    }

    @Test fun childCountAndFieldStatus() {
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", name = "AKAR"),
            back("200501010002", "2005-01-01", "M", "2031-01-01"),                       // boy before 2009
            back("201101010003", "2011-01-01", "F", "2026-01-01", issue = "2020-01-02"),  // girl
            back("201001010004", "2010-01-01", "M", "2026-02-02", issue = "2020-02-03"),
            back("201201010005", "2012-01-01", "F", "2026-02-02"),
            back("201401010006", "2014-01-01", "F", "2026-02-02"),
            back("201601010007", "2016-01-01", "M", "2026-02-02"),                       // 5th counted → over 4
        ), listOf(front("198001010001", "ئاکار", "جبار", "حسن"), front("201001010004", "ئادەم", "ئاکار", "جبار")), 8))
        val f = Assembler().build(pages).single()
        val byNid = f.members.associateBy { it.nid }
        assertFalse(byNid["200501010002"]!!.counted)
        assertTrue(byNid["201101010003"]!!.counted)
        assertEquals(4, f.children.count { it.counted })
        assertFalse(byNid["201601010007"]!!.counted)
        val adam = byNid["201001010004"]!!
        assertEquals(mapOf("nid" to '✔', "birth" to '✔', "issue" to '✔', "expiry" to '✔'), adam.fieldStatus.toMap())
        assertEquals('⚠', byNid["201201010005"]!!.fieldStatus["nid"])       // no front
    }
}
