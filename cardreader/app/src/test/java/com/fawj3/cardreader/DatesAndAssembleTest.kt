package com.fawj3.cardreader

import com.fawj3.cardreader.core.*
import org.junit.Assert.*
import org.junit.Test

class DatesAndAssembleTest {
    @Test fun tenYearRule() {
        val r = Assembler.issueFor(listOf("2021-05-10"), "2031-05-09", "1985-01-01")
        assertEquals("2021-05-10", r.issue); assertEquals(Assembler.F_OK, r.flag)
    }

    @Test fun sixYearRule() {
        val r = Assembler.issueFor(listOf("2020-02-03"), "2026-02-02", "2008-01-01")
        assertEquals("2020-02-03", r.issue); assertEquals(Assembler.F_OK, r.flag)
    }

    @Test fun computedWhenUnreadable() {
        val adult = Assembler.issueFor(emptyList(), "2031-05-09", "1985-01-01")
        assertEquals("2021-05-10", adult.issue); assertEquals(Assembler.F_COMPUTED, adult.flag)
        val child = Assembler.issueFor(emptyList(), "2026-02-02", "2010-01-01")
        assertEquals("2020-02-03", child.issue); assertEquals(Assembler.F_COMPUTED, child.flag)
    }

    @Test fun age12Cap() {
        // child born 2016-04-20: card capped at 12th birthday − 1 day
        val birth = "2016-04-20"; val exp = Dates.age12Cap(birth)
        assertEquals("2028-04-19", exp)
        assertEquals(Assembler.F_NEEDS_SCAN, Assembler.issueFor(emptyList(), exp, birth).flag)
        assertEquals("2023-01-15", Assembler.issueFor(listOf("2023-01-15"), exp, birth).issue)
    }

    @Test fun leapDay() {
        assertEquals("2030-02-28", Dates.addYears("2020-02-29", 10))
    }

    @Test fun backText() {
        assertEquals(listOf("2021-05-10", "2031-05-09"), CardText.dates("تاريخ الاصدار 2021/05/10\nتاريخ النفاذ 2O31/5/09"))
        assertEquals("1315L0M73740011901", CardText.familyNumber("الرقم العائلي 1315L0M737400 11901"))
        assertEquals("1317E3671504835014", CardText.familyNumber("x 1317E3671504835014 y"))
        assertNull(CardText.familyNumber("IDIRQA123456789"))
    }

    private fun back(nid: String, birth: String, sex: String, exp: String, fam: String, dates: List<String> = emptyList(), name: String = "") =
        BackRead(Mrz(nid, "A1", birth, sex, exp, name, true, true, true), dates, fam, Box(0, 0, 10, 10), Box(0, 0, 10, 10), "")

    private fun front(nid: String, name: String, father: String, grand: String, mother: String = "") =
        FrontRead(nid, Box(0, 0, 10, 10), Box(0, 0, 10, 10), Box(0, 0, 10, 10), FrontNames(name, father, grand, mother, "", null, "tesseract"))

    @Test fun familyNumberMergeAndRoles() {
        val fam = "1315L0M73740011901"
        val famTypo = "1315L0M73740011907"   // 1 char off
        val pages = listOf(
            PageResult(0, listOf(
                back("198001010001", "1980-01-01", "M", "2031-01-01", fam),
                back("198501010002", "1985-01-01", "F", "2031-01-01", fam),
                back("201001010003", "2010-01-01", "M", "2026-01-01", famTypo),
                back("201201010004", "2012-01-01", "F", "2024-01-01", fam),
            ), listOf(
                front("198001010001", "ئاکار", "جبار", "حسن"),
                front("198501010002", "دنیا", "عمر", "علی"),
                front("201001010003", "ئادەم", "ئاکار", "جبار", "دنیا"),
                front("201201010005", "سارا", "ئاکار", "جبار", "دنیا"),  // NID read with 1 wrong digit
            ), 10))
        val fams = Assembler().build(pages)
        assertEquals(1, fams.size)
        val f = fams[0]
        assertEquals(fam, f.key)
        assertEquals(4, f.members.size)
        assertEquals("198001010001", f.peshmerga?.nid)
        assertEquals("198501010002", f.wife?.nid)
        assertEquals(2, f.children.size)
        val boy = f.members.first { it.nid == "201001010003" }
        assertTrue(boy.flags.any { it.code == "fam_fix" })
        val girl = f.members.first { it.nid == "201201010004" }
        assertEquals("سارا", girl.name)
        assertTrue(girl.flags.any { it.code == "nid_diff" })
    }

    @Test fun nameConsistencyFlags() {
        val fam = "1315L0M73740011901"
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", fam),
            back("201001010003", "2010-01-01", "M", "2026-01-01", fam),
        ), listOf(
            front("198001010001", "ئاکار", "جبار", "حسن"),
            front("201001010003", "ئادەم", "ناکار", "جبار"),
        ), 4))
        val f = Assembler().build(pages)[0]
        val child = f.children.single()
        val flag = child.flags.first { it.code == "father_diff" }
        assertEquals("ئاکار", flag.suggestion)
    }

    @Test fun editsSurviveAndMoveRole() {
        val fam = "1315L0M73740011901"
        val pages = listOf(PageResult(0, listOf(
            back("198001010001", "1980-01-01", "M", "2031-01-01", fam),
            back("200001010009", "2000-01-01", "M", "2031-01-01", fam),
        ), listOf(front("198001010001", "ئاکار", "جبار", "حسن")), 4))
        val edits = mapOf(
            "200001010009" to PersonEdit("200001010009", mapOf("name" to "هێمن"), role = "s"),
            "198001010001" to PersonEdit("198001010001", role = "c"),
        )
        val f = Assembler().build(pages, edits)[0]
        assertEquals("200001010009", f.peshmerga?.nid)
        assertEquals("هێمن", f.peshmerga?.name)
        assertTrue("name" in f.peshmerga!!.edited)
    }

    @Test fun contractDigitsOnly() {
        assertEquals("351", contractDigits("351/م.ن/2008"))
        assertEquals("", contractDigits("—"))
    }
}

class RosterTest {
    private fun back(nid: String, birth: String, sex: String, fam: String) =
        BackRead(Mrz(nid, "A1", birth, sex, "2031-01-01", "", true, true, true), emptyList(), fam, Box(0, 0, 10, 10), Box(0, 0, 10, 10), "")
    private fun front(nid: String, name: String, father: String, grand: String, mother: String = "") =
        FrontRead(nid, Box(0, 0, 10, 10), Box(0, 0, 10, 10), Box(0, 0, 10, 10), FrontNames(name, father, grand, mother, "", null, "gemini"))

    @Test fun splitsSharedFamilyNumberPerListedPeshmerga() {
        val fam = "1315L0M73740011901"
        // father (listed) and his married son (also listed) still on one household card number
        val pages = listOf(PageResult(0, listOf(
            back("196001010001", "1960-01-01", "M", fam), back("196301010002", "1963-01-01", "F", fam),
            back("198801010003", "1988-01-01", "M", fam), back("199201010004", "1992-01-01", "F", fam),
            back("201501010005", "2015-01-01", "M", fam), back("200501010006", "2005-01-01", "F", fam),
        ), listOf(
            front("196001010001", "جبار", "حسن", "علی"), front("196301010002", "فاطمە", "عمر", "علی"),
            front("198801010003", "ئاکار", "جبار", "حسن", "فاطمە"), front("199201010004", "دنیا", "کریم", "رشید"),
            front("201501010005", "ئادەم", "ئاکار", "جبار", "دنیا"), front("200501010006", "سارا", "جبار", "حسن", "فاطمە"),
        ), 10))
        val roster = UpnList.fromRows(listOf(
            listOf("UPN", "ناوی پێشمەرگە", "ژمارەی کارتی نیشتمانی", "گروپ"),
            listOf("U1", "جبار حسن علی", "196001010001", "G1"),
            listOf("U2", "ئاکار جبار حسن", "198801010003", "G2"),
        ))
        val fams = Assembler(roster = roster).build(pages)
        assertEquals(2, fams.size)
        val f1 = fams.first { it.upn == "U1" }; val f2 = fams.first { it.upn == "U2" }
        assertEquals("جبار حسن علی", f1.title); assertEquals("ئاکار جبار حسن", f2.title)
        assertEquals("196001010001", f1.peshmerga?.nid); assertEquals("196301010002", f1.wife?.nid)
        assertEquals(listOf("200501010006"), f1.children.map { it.nid })
        assertEquals("198801010003", f2.peshmerga?.nid); assertEquals("199201010004", f2.wife?.nid)
        assertEquals(listOf("201501010005"), f2.children.map { it.nid })
        assertTrue(roster.missing(fams).isEmpty())
    }

    @Test fun listWithoutHeaderAndScientificNids() {
        val l = UpnList.fromRows(listOf(listOf("U7", "کارزان علی محمد", "1.98501010007E11")))
        assertEquals("198501010007", l.entries.single().nid); assertEquals("U7", l.entries.single().upn)
        assertEquals("کارزان علی محمد", l.entries.single().name)
    }
}
