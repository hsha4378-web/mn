package com.fawj3.cardreader

import com.fawj3.cardreader.core.*
import org.junit.Assert.*
import org.junit.Test

class PageAnalyzerTest {
    private fun l(t: String, x: Int, y: Int, w: Int, h: Int = 30) = OcrLine(t, Box(x, y, x + w, y + h))

    @Test fun findsBackAndFrontOnTwoColumnPage() {
        val c = MrzParser::check
        val doc = "A12345678"; val nid = "198512345678"
        val l1 = ("IDIRQ" + doc + c(doc) + nid).padEnd(30, '<')
        val b = "850312"; val e = "310311"
        val l2 = (b + c(b) + "M" + e + c(e) + "IRQ").padEnd(30, '<')
        val lines = listOf(
            // back on the left column
            l("2021/03/12", 100, 200, 200),
            l("1315L0M73740011901", 100, 260, 380),
            l(l1, 60, 520, 780), l(l2, 60, 570, 780), l("<<KARZAN<<<<<<<<<<<<<<<<<<<<<".padEnd(30, '<'), 60, 620, 780),
            // front on the right column
            l("198512345678", 1250, 120, 330, 45),
        )
        val r = PageAnalyzer.analyze(lines, 1900, 2690)
        assertEquals(1, r.backs.size)
        val back = r.backs[0]
        assertEquals(nid, back.mrz.nid)
        assertEquals("1315L0M73740011901", back.fam)
        assertEquals(listOf("2021-03-12"), back.dates)
        assertEquals("KARZAN", back.mrz.name)
        assertEquals(1, r.fronts.size)
        assertEquals(nid, r.fronts[0].nid)
        assertTrue(r.fronts[0].nameBox.y0 > r.fronts[0].nidBox.y1)
    }

    @Test fun frontTextParsing() {
        val t = "الاسم / ناو : کارزان\nالأب / باوک : محمد\nالجد / بابیر : علی\nاللقب / نازناو :\nالأم / دایک : شیلان\nالجد / بابیر : حسن\nالجنس / ڕەگەز : ذكر"
        val n = CardText.parseFront(t)
        assertEquals("کارزان", n.name); assertEquals("محمد", n.father); assertEquals("علی", n.grand)
        assertEquals("شیلان", n.mother); assertEquals("حسن", n.motherFather); assertEquals("M", n.sex)
    }
}

class NidTokenTest {
    @Test fun nidGluedToNoise() {
        val lines = listOf(OcrLine("ea 1985 1234 5678 wl", Box(1000, 100, 1600, 140)))
        val r = PageAnalyzer.analyze(lines, 1900, 2690)
        org.junit.Assert.assertEquals("198512345678", r.fronts.single().nid)
    }

    @Test fun stripsIccProfile() {
        val app2 = byteArrayOf(0xFF.toByte(), 0xE2.toByte(), 0, 16) + "ICC_PROFILE\u0000\u0001\u0001".toByteArray(Charsets.ISO_8859_1)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + app2 + byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0, 2, 1, 2, 0xFF.toByte(), 0xD9.toByte())
        val out = com.fawj3.cardreader.export.PdfWriter.stripIcc(jpeg)
        org.junit.Assert.assertEquals(jpeg.size - app2.size, out.size)
        org.junit.Assert.assertFalse(String(out, Charsets.ISO_8859_1).contains("ICC_PROFILE"))
    }
}

class UserReportedBugsTest {
    private val c = com.fawj3.cardreader.core.MrzParser::check
    private fun l2(b: String, sex: Char, e: String) = (b + c(b) + sex + e + c(e) + "IRQ").padEnd(30, '<')

    @Test fun birthNotTakenFromExpiryWhenOcrDropsFirstChar() {
        val doc = "A12345678"
        val l1 = ("IDIRQ" + doc + c(doc) + "199012345678").padEnd(30, '<')
        val line2 = l2("900215", 'M', "320101").drop(1)          // OCR lost the first digit
        val m = MrzParser.parse("$l1\n$line2\n<<KARZAN<<<<<<<<<<<<<<<<<<<<<")!!
        org.junit.Assert.assertEquals("2032-01-01", m.expiry)
        org.junit.Assert.assertTrue(m.birth == null || m.birth!! < m.expiry!!)
        val extra = "K" + l2("900215", 'M', "320101")              // OCR added a char
        val m2 = MrzParser.parse("$l1\n$extra")!!
        org.junit.Assert.assertEquals("1990-02-15", m2.birth); org.junit.Assert.assertEquals("2032-01-01", m2.expiry)
        org.junit.Assert.assertTrue(m2.okBirth && m2.okExpiry)
    }

    @Test fun labelIsNotTheName() {
        org.junit.Assert.assertEquals("کارزان", CardText.stripLabel("الاسم / ناو : کارزان"))
        org.junit.Assert.assertEquals("کارزان", CardText.stripLabel("کارزان : ناو / الاسم"))
        org.junit.Assert.assertEquals("کارزان", CardText.stripLabel("ناو کارزان"))
        org.junit.Assert.assertEquals("محمد علی", CardText.stripLabel("الأب / باوک: محمد علی"))
        org.junit.Assert.assertEquals("نارین", CardText.stripLabel("الاسم / ناو : نارین"))   // a real name starting like a label
        org.junit.Assert.assertEquals("ناز", CardText.stripLabel("ناو: ناز"))
        val n = CardText.parseFront("الاسم / ناو :\nکارزان\nالأب / باوک : محمد")
        org.junit.Assert.assertEquals("کارزان", n.name); org.junit.Assert.assertEquals("محمد", n.father)
    }
}
