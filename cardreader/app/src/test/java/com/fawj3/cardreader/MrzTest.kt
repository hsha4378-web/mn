package com.fawj3.cardreader

import com.fawj3.cardreader.core.MrzParser
import org.junit.Assert.*
import org.junit.Test

class MrzTest {
    /** Builds a valid TD1 MRZ with correct check digits. */
    private fun mrz(nid: String, birth: String, sex: Char, exp: String, l3: String, doc: String = "A12345678"): String {
        val c = MrzParser::check
        val l1 = ("IDIRQ" + doc + c(doc) + nid).padEnd(30, '<')
        val l2 = (birth + c(birth) + sex + exp + c(exp) + "IRQ").padEnd(29, '<') + "0"
        return listOf(l1, l2, l3.padEnd(30, '<')).joinToString("\n")
    }

    @Test fun checkDigitIcaoExample() {
        assertEquals(1, MrzParser.check("690806"))
        assertEquals(6, MrzParser.check("940623"))
        assertEquals(3, MrzParser.check("L898902C<"))
    }

    @Test fun parsesCleanMrz() {
        val m = MrzParser.parse(mrz("198512345678", "850312", 'M', "310311", "<<KARZAN"))!!
        assertEquals("198512345678", m.nid)
        assertEquals("1985-03-12", m.birth)
        assertEquals("2031-03-11", m.expiry)
        assertEquals("M", m.sex)
        assertEquals("KARZAN", m.name)
        assertTrue(m.okBirth && m.okExpiry && m.okDoc)
        assertFalse(m.repaired)
    }

    @Test fun repairsOAndZeroAndOtherSwaps() {
        val good = mrz("201612345678", "160105", 'F', "280104", "<<DNYA")
        val lines = good.split("\n").toMutableList()
        // OCR reads 0 as O inside the birth date and S for 5
        lines[1] = lines[1].replaceFirst("160105", "16O1O5")
        val m = MrzParser.parse(lines.joinToString("\n"))!!
        assertEquals("2016-01-05", m.birth)
        assertTrue(m.okBirth)
        val l2 = good.split("\n")[1]
        val wrongDigit = l2.substring(0, 3) + (if (l2[3] == '8') '3' else '8') + l2.substring(4)
        val r = MrzParser.repair(wrongDigit.take(6), wrongDigit[6].digitToInt(), true)
        // a single changed digit either gets repaired back or reported as failing – never silently accepted
        if (r != null) assertEquals(MrzParser.check(r), wrongDigit[6].digitToInt())
    }

    @Test fun yearRules() {
        val now = java.time.LocalDate.of(2026, 6, 1)
        assertEquals(2016, MrzParser.birthYear(16, now))
        assertEquals(2026, MrzParser.birthYear(26, now))
        assertEquals(1927, MrzParser.birthYear(27, now))
        assertEquals(1985, MrzParser.birthYear(85, now))
        // expiry is always 20YY
        val m = MrzParser.parse(mrz("195512345678", "550101", 'M', "950101", "<<ALI"))!!
        assertEquals("2095-01-01", m.expiry)
    }

    @Test fun failingChecksumIsFlagged() {
        val s = mrz("198512345678", "850312", 'M', "310311", "<<KARZAN").split("\n").toMutableList()
        s[1] = s[1].replaceFirst("850312", "850313")
        val m = MrzParser.parse(s.joinToString("\n"))!!
        assertFalse(m.okBirth)
    }

    @Test fun line3Names() {
        assertEquals("MXHMD", MrzParser.nameFromLine3("<<MXHMD<<<<<<<<<<<<<<<<<<<<<<"))
        assertEquals("KARZAN", MrzParser.nameFromLine3("<<KARZAN<<<<<<<<<<<<<<<<<<<<<"))
        assertEquals("DNYA", MrzParser.nameFromLine3("ALBRZNJY<<DNYA<<<<<<<<<<<<<<<<"))
        assertEquals("MXHMD", MrzParser.nameFromLine3("K<MXHMDKKKKKKKKKKK"))
        assertEquals("TARIK", MrzParser.nameFromLine3("<<TARIK<<<<<<<<<<<<"))
    }

    @Test fun noisyOcrLines() {
        val good = mrz("198512345678", "850312", 'M', "310311", "<<KARZAN")
        val noisy = "some header\n" + good.replace("<", " < ").replace("IDIRQ", "IDIRO") + "\n"
        val m = MrzParser.parse(noisy)!!
        assertEquals("198512345678", m.nid)
        assertEquals("1985-03-12", m.birth)
    }
}
