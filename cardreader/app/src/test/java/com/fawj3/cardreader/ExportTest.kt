package com.fawj3.cardreader

import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.export.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExportTest {
    private fun template() = XlsxReader.read(javaClass.classLoader!!.getResourceAsStream("ministry_template.xlsx"))

    private fun family(): Family {
        fun p(nid: String, role: Role, name: String, father: String, grand: String, sex: String, birth: String) =
            Person(nid, birth = birth, sex = sex, expiry = "2031-05-09", issue = "2021-05-10", issueFlag = "ok",
                fam = "1315L0M73740011901", name = name, father = father, grand = grand, role = role, hasBack = true, hasFront = true)
        return Family("1315L0M73740011901", mutableListOf(
            p("198001010001", Role.PESHMERGA, "ئاکار", "جبار", "حسن", "M", "1980-01-01"),
            p("198501010002", Role.WIFE, "دنیا", "عمر", "علی", "F", "1985-01-01"),
            p("201001010003", Role.CHILD, "ئادەم", "ئاکار", "جبار", "M", "2010-03-07"),
        ), marriageDate = "2008-06-01", contractNo = "351/م.ن/2008", upn = "U123")
    }

    @Test fun headersEqualTemplate() {
        val tpl = template()
        assertEquals(listOf(Headers.SHEET_EMPLOYEE, Headers.SHEET_SPOUSE, Headers.SHEET_CHILDREN), tpl.map { it.name })
        assertEquals(tpl[0].rows[0], Headers.EMPLOYEE)
        assertEquals(tpl[1].rows[0], Headers.SPOUSE)
        assertEquals(tpl[2].rows[0], Headers.CHILDREN)

        val ours = XlsxReader.read(MinistryExport.build(listOf(family())).toBytes().inputStream())
        assertEquals(tpl.map { it.name }, ours.map { it.name })
        for (i in 0..2) assertEquals(tpl[i].rows[0], ours[i].rows[0])
    }

    @Test fun ministryRows() {
        val ours = XlsxReader.read(MinistryExport.build(listOf(family())).toBytes().inputStream())
        val emp = ours[0].rows[1]
        assertEquals(listOf("U123", "ئاکار جبار حسن", "198001010001", "1315L0M73740011901", "", "10", "05", "2021", "09", "05", "2031"), emp)
        val sp = ours[1].rows[1]
        assertEquals("دنیا عمر علی", sp[2]); assertEquals("01", sp[7]); assertEquals("06", sp[8]); assertEquals("2008", sp[9]); assertEquals("351", sp[10])
        val ch = ours[2].rows[1]
        assertEquals("ئادەم ئاکار جبار", ch[2]); assertEquals("نێر", ch[3]); assertEquals(listOf("07", "03", "2010"), ch.subList(4, 7))
    }

    @Test fun scanCheckPatch() {
        val s = ScanCheckExport.build(listOf(family()), { UpnInfo("U123", "ئاکار جبار حسن", "198001010001", "77", "نەقیب", "G1", "فەوجی ٣", "0750") }, 1_700_000_000L)
        val o = JSONObject(s)
        assertEquals(5, o.getInt("v")); assertEquals("Scan_Check", o.getString("app"))
        val e = o.getJSONObject("patch").getJSONObject("U123")
        assertEquals("77", e.getString("s")); assertEquals(1_700_000_000L, e.getLong("pv"))
        assertEquals(3, e.getJSONArray("fm").length())
        assertEquals("c", e.getJSONArray("fm").getJSONArray(2).getString(0))
        assertEquals("351", e.getString("mc"))
        assertEquals("ئادەم", e.getJSONObject("f").getJSONArray("c").getJSONArray(0).getString(0))
        assertEquals("2010", e.getJSONObject("f").getJSONArray("c").getJSONArray(0).getString(1))
    }

    @Test fun upnListDetectsColumns() {
        val rows = listOf(
            listOf("UPN", "ناوی سیانی", "ژمارەی کارتی نیشتمانی", "ز", "پلە", "مۆبایل"),
            listOf("U123", "ئاکار جبار حسن", "198001010001", "77", "نەقیب", "0750"),
            listOf("U999", "کارزان علی محمد", "197001010001", "78", "ڕائید", "0751"),
        )
        val l = UpnList.fromRows(rows)
        val pesh = family().peshmerga
        assertEquals("U123", l.match(pesh)?.upn)
        val byName = pesh!!.copy(nid = "000000000000")
        assertEquals("U123", l.match(byName)?.upn)
        assertEquals("77", l.match(pesh)?.zNo)
    }

    @Test fun pdfIsWellFormed() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val pdf = String(PdfWriter.write(listOf(PdfWriter.Image(jpeg, 100, 141), PdfWriter.Image(jpeg, 200, 100))), Charsets.ISO_8859_1)
        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue(pdf.contains("/Count 2"))
        assertTrue(pdf.contains("/DCTDecode"))
        assertFalse(pdf.contains("ICCBased"))
        assertTrue(pdf.trimEnd().endsWith("%%EOF"))
    }

    @Test fun csvHasBom() {
        val csv = TableExport.csv(listOf(family()))
        assertEquals(0xEF.toByte(), csv[0])
    }
}
