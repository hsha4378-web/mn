package com.fawj3.cardreader

import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.export.MinistryExport
import com.fawj3.cardreader.export.UpnInfo
import com.fawj3.cardreader.export.XlsxReader
import org.junit.Assert.*
import org.junit.Test

class GuidedTest {
    private val roster = listOf(
        UpnInfo("U1001", "مریوان محمد ئەحمەد", "198512345678", "12"),
        UpnInfo("U1002", "کاروان علی حسن", "199011112222", "13"),
        UpnInfo("U1003", "شێرزاد کەریم ڕەشید", "198801010101", ""),
    )
    private val box = Box(0, 0, 10, 10)
    private val fam = "1234567890ABCDEFGH"

    private fun back(nid: String, doc: String, birth: String, sex: String, exp: String, name: String, ok: Boolean = true, issue: String? = null, f: String = fam) =
        BackRead(Mrz(nid, doc, birth, sex, exp, name, ok, ok, ok), emptyList(), f, box, box, "", issueTxt = issue, via = "card")
    private fun front(nid: String, doc: String, name: String, father: String, grand: String, mother: String = "") =
        FrontRead(nid, box, box, box, FrontNames(name, father, grand, mother, "", null, "tesseract"), docNo = doc, via = "card")

    @Test fun searchByNameUpnNidAndKurdishLetters() {
        assertEquals("U1001", RosterSearch.search(roster, "مریوان").single().upn)
        assertEquals("U1001", RosterSearch.search(roster, "مریوان محمد").single().upn)
        assertEquals("U1001", RosterSearch.search(roster, "u1001").single().upn)
        assertEquals("U1001", RosterSearch.search(roster, "198512345678").single().upn)
        assertEquals("U1001", RosterSearch.search(roster, "١٩٨٥١٢٣").single().upn)   // Arabic-Indic digits
        assertEquals("U1001", RosterSearch.search(roster, "ئەحمه").single().upn)    // ه vs ە
        assertEquals("U1002", RosterSearch.search(roster, "علي").single().upn)      // ي vs ی
        assertEquals("U1002", RosterSearch.search(roster, "حسن کاروان").single().upn)  // word order
        assertEquals(3, RosterSearch.search(roster, "").size)
        assertTrue(RosterSearch.search(roster, "زانا").isEmpty())
    }

    @Test fun setupAddRemove() {
        val s = Guided.setupSlots("U1001", 1, 3)
        assertEquals(5, s.size)
        assertEquals(listOf(SlotRole.PESH, SlotRole.WIFE, SlotRole.CHILD, SlotRole.CHILD, SlotRole.CHILD), s.map { it.role })
        val added = s + Guided.newChild("U1001", s)
        assertEquals(4, added.count { it.role == SlotRole.CHILD })
        assertEquals(13, added.last().order)
        val removed = added.filterNot { it.order == 11 }
        assertEquals(3, removed.count { it.role == SlotRole.CHILD })
        assertEquals(0 to 10, Guided.progress(s))
        assertEquals(Guided.State.NOT_STARTED, Guided.state(GuidedProfile("U1001", true), s))
        assertEquals("منداڵ ٢", s[3].label(1))
    }

    @Test fun captureChecks() {
        val good = back("198512345678", "AL7279172", "1985-03-01", "M", "2031-05-01", "MARYWAN")
        assertNull(Guided.acceptBack(good))
        assertEquals(Guided.ERR_MRZ, Guided.acceptBack(back("198512345678", "AL7279172", "1985-03-01", "M", "2031-05-01", "MARYWAN", ok = false)))
        assertEquals(Guided.ERR_MRZ, Guided.acceptBack(good.copy(mrz = good.mrz.copy(nid = null))))

        assertNull(Guided.frontMatchesBack(front("198512345678", "AL7279172", "مریوان", "محمد", "ئەحمەد"), good))
        assertEquals(Guided.ERR_PAIR, Guided.frontMatchesBack(front("199011112222", "AL7279172", "x", "y", "z"), good))
        assertEquals(Guided.ERR_PAIR, Guided.frontMatchesBack(front("198512345678", "AB0000001", "x", "y", "z"), good))
        assertNull(Guided.frontMatchesBack(front("199011112222", "AB0000001", "x", "y", "z"), null))

        assertEquals("ئەم کارتە هی مریوان محمد ئەحمەد نییە", Guided.checkPesh(SlotRole.PESH, "199011112222", roster[0]))
        assertNull(Guided.checkPesh(SlotRole.PESH, "198512345678", roster[0]))
        assertNull(Guided.checkPesh(SlotRole.CHILD, "201500000001", roster[0]))

        val a = GuidedSlot(1, "U1001", SlotRole.PESH, 0, back = good)
        assertEquals(1L, Guided.duplicate("198512345678", 2, listOf(a))?.id)
        assertNull(Guided.duplicate("198512345678", 1, listOf(a)))
    }

    private fun completeFamily(): Family {
        val slots = listOf(
            GuidedSlot(1, "U1001", SlotRole.PESH, 0,
                back = back("198512345678", "AL7279172", "1985-03-01", "M", "2031-05-01", "MARYWAN", issue = "2021-05-02"),
                front = front("198512345678", "AL7279172", "مریوان", "محەمەد", "ئەحمەد")),
            GuidedSlot(2, "U1001", SlotRole.WIFE, 1,
                back = back("198700000002", "AL0000002", "1987-01-01", "F", "2030-01-01", "SHLER", issue = "2020-01-02"),
                front = front("198700000002", "AL0000002", "شلێر", "کەریم", "حەمە")),
            GuidedSlot(3, "U1001", SlotRole.CHILD, 10,
                back = back("201500000003", "AL0000003", "2015-02-02", "M", "2027-02-02", "ARAZ", issue = "2021-02-03"),
                front = front("201500000003", "AL0000003", "ئاراز", "مریوان", "محمد", "شلێر")),
        )
        return Guided.family(roster[0], GuidedProfile("U1001", true, "2010-05-05", "351"), slots)
    }

    @Test fun familyUsesRosterAndPeshNames() {
        val f = completeFamily()
        val pesh = f.peshmerga!!; val wife = f.wife!!; val child = f.children.single()
        assertEquals(listOf("مریوان", "محمد", "ئەحمەد"), listOf(pesh.name, pesh.father, pesh.grand))
        assertEquals("roster", pesh.nameEngine)
        assertEquals("ئاراز", child.name)
        assertEquals("مریوان", child.father); assertEquals("محمد", child.grand)
        assertEquals("شلێر", wife.name)
        assertEquals(fam, f.key)
        assertFalse(f.newlyMarried)
        assertNull(pesh.flags.firstOrNull { it.code == "pesh_nid" })
    }

    @Test fun familyDetectsWrongPeshAndWrongChild() {
        val slots = listOf(
            GuidedSlot(1, "U1001", SlotRole.PESH, 0, back = back("199011112222", "AL7279172", "1990-01-01", "M", "2031-05-01", "KARWAN")),
            GuidedSlot(3, "U1001", SlotRole.CHILD, 10,
                back = back("201500000003", "AL0000003", "2015-02-02", "M", "2027-02-02", "ARAZ", f = "999999999999999999"),
                front = front("201500000003", "AL0000003", "ئاراز", "سەردار", "ڕەشید")),
        )
        val f = Guided.family(roster[0], GuidedProfile("U1001", true), slots)
        assertTrue(f.peshmerga!!.flags.any { it.code == "pesh_nid" && it.message == "ئەم کارتە هی مریوان محمد ئەحمەد نییە" })
        val c = f.children.single()
        assertTrue(c.flags.any { it.code == "not_child" })
        assertTrue(c.flags.any { it.code == "fam_other" })
        assertTrue(Guided.hasErrors(f))
    }

    @Test fun completeFamilyExportsTemplateStructure() {
        val tpl = XlsxReader.read(javaClass.classLoader!!.getResourceAsStream("ministry_template.xlsx"))
        val out = XlsxReader.read(MinistryExport.build(listOf(completeFamily())).toBytes().inputStream())
        assertEquals(tpl.map { it.name }, out.map { it.name })
        for (i in tpl.indices) assertEquals(tpl[i].rows.first().map { it.trim() }, out[i].rows.first().map { it.trim() })
        assertEquals(2, out[0].rows.size)     // header + peshmerga
        assertEquals(2, out[1].rows.size)     // header + wife
        assertEquals(2, out[2].rows.size)     // header + child
        assertTrue(out[2].rows[1].any { it.contains("ئاراز") })
    }

    @Test fun pdfName() {
        assertEquals("ز12 - مریوان محمد ئەحمەد - کارتەکان.pdf", Guided.fileName(roster[0]))
        assertEquals("U1003 - شێرزاد کەریم ڕەشید - کارتەکان.pdf", Guided.fileName(roster[2]))
    }

    @Test fun liveChecks() {
        val w = 360; val h = 640
        fun img(card: Boolean, light: Int = 255, glare: Boolean = false): IntArray {
            val px = IntArray(w * h) { (0xFF shl 24) or (light shl 16) or (light shl 8) or light }
            if (card) {
                val cw = 334; val ch = (cw / 1.586).toInt(); val x0 = (w - cw) / 2; val y0 = (h - ch) / 2
                for (y in y0 until y0 + ch) for (x in x0 until x0 + cw) {
                    val text = (y / 6) % 3 == 0 && (x / 4) % 2 == 0          // dark "text" strokes → sharp
                    val shine = glare && x in x0 + 40 until x0 + 140 && y in y0 + 30 until y0 + 120
                    val (r, g, b) = when { shine -> Triple(255, 255, 255); text -> Triple(30, 30, 30); else -> Triple(200 * light / 255, 170 * light / 255, 120 * light / 255) }
                    px[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return px
        }
        val frame = LiveCheck.frameInImage(w, h, 0, 0)
        val good = LiveCheck.check(img(true), w, h, frame)
        assertTrue(good.hints.toString(), good.ok)
        assertTrue(good.fill >= LiveCheck.MIN_FILL)
        assertTrue(LiveCheck.Hint.NO_CARD in LiveCheck.check(img(false), w, h, frame).hints)
        assertTrue(LiveCheck.Hint.GLARE in LiveCheck.check(img(true, glare = true), w, h, frame).hints)
        assertTrue(LiveCheck.Hint.DARK in LiveCheck.check(img(true, light = 60), w, h, frame).hints)
        // view 1080×2340 shows a 3:4 image with FILL_CENTER: the frame is wider than 90 % of the image
        val f2 = LiveCheck.frameInImage(360, 480, 1080, 2340)
        assertTrue(f2.w > 0.9 * 360 * 0.5 && f2.w < 360)
    }
}
