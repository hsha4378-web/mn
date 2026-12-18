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
